'use strict';
// Le bon bloc : on pose une map (sol de laine blanche et bleue, coins et spawns), on lance l'épreuve avec Bob intrus.
// Vérifie : arène complète, téléportation sur la map, annonce du bloc à l'intrus 0,5 s avant les autres, barre d'inventaire
// remplie, disparition du sol non annoncé, éliminations en spectateur, puis tout remis à neuf (sol, barre, mode de jeu).
// Les bots n'envoient aucun mouvement : ils ne tombent pas tout seuls. Le scénario fait « tomber » ceux qui sont sur le sol
// disparu en les téléportant sous la map.
const assert = require('node:assert/strict');

const Y = -60; // les pieds ; le sol est au bloc y = -61
const FLOOR = { white: [300, 304], blue: [305, 309] }; // x du sol de chaque couleur ; z de 300 à 304
const ITEM = { blanche: 'white_wool', bleue: 'blue_wool' };

const spawns = () => {
  // Les 4 premiers : deux sur le blanc, deux sur le bleu, quelle que soit la façon dont les joueurs sont répartis.
  const list = [[301.5, 300.5], [302.5, 300.5], [307.5, 300.5], [308.5, 300.5]];
  for (let i = 0; i < 11; i++) list.push([300.5 + i % 10, 302.5 + Math.floor(i / 10)]);
  return list;
};

module.exports = {
  name: 'Le bon bloc : annonce décalée pour l\'intrus, sol qui disparaît, éliminations, tout remis à neuf',
  timeout: 240000,
  async run(ctx) {
    const game = 'bon_bloc';
    // 1. Le décor : un sol de deux couleurs, sur le sol plat du monde de test.
    await ctx.placeAt(300.5, Y, 300.5, `point poser ${game} map1_coin`);
    await ctx.placeAt(309.5, Y, 304.5, `point poser ${game} map1_coin`);
    await ctx.raw('/fill 300 -61 300 304 -61 304 minecraft:white_wool', 800);
    await ctx.raw('/fill 305 -61 300 309 -61 304 minecraft:blue_wool', 800);
    for (const [x, z] of spawns()) await ctx.placeAt(x, Y, z, `point poser ${game} map1_spawn`);
    let lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /Le bon bloc/, lines);
    assert.match(lines, /✘ Le bon bloc/, 'incomplet : le point spectateur manque encore');
    await ctx.placeAt(310.5, Y, 306.5, `point poser ${game} spectateur`);
    lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /✔ Le bon bloc/, lines);

    // 2. Lancement : Bob est l'intrus. On passe conseil, roue et règles pour arriver à l'épreuve.
    const before = new Map(ctx.everyone.map((c) => [c, c.hotbar(0)]));
    const answer = (await ctx.cmd(`tester ${game} intrus Bob`, 500)).join(' | ');
    assert.match(answer, /Intrus imposé : Bob/, answer);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 300);
    await ctx.cmd('skip', 300);
    await ctx.waitPhase('BRIEFING', 10000);
    await ctx.cmd('skip', 300);
    await ctx.waitPhase('RUNNING', 10000);

    // 3. Tout le monde est téléporté sur la map et regarde 10 s sans annonce.
    for (const c of ctx.everyone) {
      await c.waitUntil(() => {
        const p = c.bot.entity?.position;
        return p && p.x >= 300 && p.x <= 310 && p.z >= 300 && p.z <= 307;
      }, { label: `${c.name} téléporté sur la map`, timeout: 20000 });
    }
    const bob = ctx.players.Bob;
    const others = [ctx.admin, ctx.players.Alice, ctx.players.Carol];
    const announce = (c) => c.waitFor('title', (e) => /^Laine (blanche|bleue)$/.test(e.text), { timeout: 30000, label: `annonce du bloc pour ${c.name}` });
    const bobTitle = await announce(bob);
    const colour = /blanche/.test(bobTitle.text) ? 'blanche' : 'bleue';
    const otherTitles = await Promise.all(others.map(announce));
    for (const t of otherTitles) {
      assert.equal(t.text, bobTitle.text, 'le même bloc pour tous');
      const gap = t.t - bobTitle.t;
      assert.ok(gap >= 250 && gap <= 1500, `les autres reçoivent l'annonce environ 0,5 s après l'intrus (écart ${gap} ms)`);
    }

    // 4. La barre d'inventaire est remplie du bloc annoncé, pour tous.
    for (const c of ctx.everyone) {
      await c.waitUntil(() => [0, 1, 2, 3, 4, 5, 6, 7, 8].every((i) => c.hotbar(i) === ITEM[colour]), { label: `barre de ${c.name} remplie de ${ITEM[colour]}` });
    }

    // 5. Au bout du délai (5 s au round 1), le sol qui n'est pas annoncé disparaît ; l'autre reste.
    const stay = colour === 'blanche' ? 301 : 307;
    const gone = colour === 'blanche' ? 307 : 301;
    const mark = ctx.admin.mark();
    const check = async (x, block) => (await ctx.raw(`/execute if block ${x} -61 300 minecraft:${block} run tellraw Admin {\"text\":\"CHECK_${x}_${block}\"}`, 500)).some((t) => t.includes(`CHECK_${x}_${block}`));
    const vanishCmd = `/execute if block ${gone} -61 300 minecraft:air unless block ${stay} -61 300 minecraft:air run tellraw Admin {\"text\":\"VANISHED\"}`;
    let vanished = false;
    for (let i = 0; i < 20 && !vanished; i++) vanished = (await ctx.raw(vanishCmd, 450)).some((t) => t.includes('VANISHED'));
    assert.ok(vanished, 'le sol non annoncé a disparu, celui qui est annoncé reste');

    // 6. Ceux qui étaient sur le sol disparu tombent (simulé) : éliminés, en spectateur, avec leur titre.
    const onGone = ctx.everyone.filter((c) => {
      const x = c.bot.entity.position.x;
      return colour === 'blanche' ? x >= 305 : x < 305;
    });
    assert.equal(onGone.length, 2, `deux bots sur chaque moitié : ${ctx.everyone.map((c) => `${c.name}:${c.bot.entity.position.x}`)}`);
    for (const c of onGone) ctx.raw(`/tp ${c.name} ${c.bot.entity.position.x} -75 ${c.bot.entity.position.z}`, 0);
    for (const c of onGone) {
      await c.waitUntil(() => c.gameMode() === 'spectator', { label: `${c.name} passe en spectateur`, timeout: 15000 });
      await c.waitFor('title', (e) => e.text === 'Éliminé', { label: `titre « Éliminé » de ${c.name}` });
    }
    const fell = ctx.admin.texts('chat', mark).filter((t) => t.includes('est tombé (round 1)'));
    assert.equal(fell.length, 2, `deux éliminations au round 1 : ${fell}`);
    for (const c of ctx.everyone.filter((x) => !onGone.includes(x))) assert.notEqual(c.gameMode(), 'spectator', `${c.name} reste en jeu`);

    // 7. On arrête l'épreuve : sol remis à neuf, barres rendues, modes de jeu rendus.
    await ctx.cmd('skip', 500);
    await ctx.waitPhase('VOTE', 15000);
    assert.ok(await check(gone, colour === 'blanche' ? 'blue_wool' : 'white_wool'), 'le sol est revenu');
    for (const c of ctx.everyone) {
      await c.waitUntil(() => c.hotbar(0) === before.get(c), { label: `barre de ${c.name} rendue` });
    }
    for (const c of onGone) await c.waitUntil(() => c.gameMode() !== 'spectator', { label: `${c.name} retrouve son mode de jeu` });
    await ctx.cmd('stop', 500);

    // 8. Pas de trace : points retirés et sol d'origine remis.
    await ctx.raw('/fill 300 -61 300 309 -61 304 minecraft:grass_block', 800);
    for (const [x, z] of spawns()) await ctx.placeAt(x, Y, z, `point retirer ${game} map1_spawn`);
    await ctx.placeAt(300.5, Y, 300.5, `point retirer ${game} map1_coin`);
    await ctx.placeAt(309.5, Y, 304.5, `point retirer ${game} map1_coin`);
    await ctx.placeAt(310.5, Y, 306.5, `point retirer ${game} spectateur`);
    lines = (await ctx.cmd('point liste bon_bloc')).join(' | ');
    assert.match(lines, /Map 1 : coin du sol 0\/2/, lines);
  },
};
