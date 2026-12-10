'use strict';
// Le bon bloc : on pose une arène (sol d'herbe, deux coins, un spawn) et un plancher de laine blanche et bleue posé ailleurs,
// puis on lance l'épreuve avec Bob intrus. Vérifie : arène complète, plancher copié dans l'arène, téléportation sur le spawn, annonce du bloc à l'intrus 1 s avant les autres, barre d'inventaire
// remplie, disparition du sol non annoncé, éliminations en spectateur, puis tout remis à neuf (arène d'herbe, plancher intact, barre, mode de jeu).
// Les bots n'envoient aucun mouvement : ils ne tombent pas tout seuls. Le scénario fait « tomber » ceux qui sont sur le sol
// disparu en les téléportant sous la map.
const assert = require('node:assert/strict');

const Y = -60; // les pieds ; le sol est au bloc y = -61
const ITEM = { blanche: 'white_wool', bleue: 'blue_wool' };
// L'arène (herbe) est en x 300 à 309, z 300 à 304 ; le plancher à copier est posé ailleurs, en x 320 à 329.

module.exports = {
  name: 'Le bon bloc : annonce décalée pour l\'intrus, sol qui disparaît, éliminations, tout remis à neuf',
  timeout: 240000,
  async run(ctx) {
    const game = 'bon_bloc';
    // 1. Le décor : l'arène sur le sol plat du monde de test, et un plancher de deux couleurs posé ailleurs.
    await ctx.placeAt(300.5, Y, 300.5, `point poser ${game} arene_coin`);
    await ctx.placeAt(309.5, Y, 304.5, `point poser ${game} arene_coin`);
    await ctx.placeAt(302.5, Y, 302.5, `point poser ${game} bonbloc_spawn`);
    let lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /✘ Le bon bloc/, lines);
    await ctx.raw('/fill 320 -61 300 324 -61 304 minecraft:white_wool', 800);
    await ctx.raw('/fill 325 -61 300 329 -61 304 minecraft:blue_wool', 800);
    await ctx.placeAt(320.5, Y, 300.5, `point poser ${game} plancher1_coin`);
    await ctx.placeAt(329.5, Y, 304.5, `point poser ${game} plancher1_coin`);
    lines = (await ctx.cmd('verifier')).join(' | ');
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

    // 3. Tout le monde est téléporté sur le spawn de l'arène, qui montre maintenant le plancher copié.
    for (const c of ctx.everyone) {
      await c.waitUntil(() => {
        const p = c.bot.entity?.position;
        return p && p.x >= 301 && p.x <= 304 && p.z >= 301 && p.z <= 304;
      }, { label: `${c.name} téléporté sur le spawn`, timeout: 20000 });
    }
    // Les bots ne bougent pas : on en répartit deux sur chaque moitié du sol pendant les 5 s d'observation.
    const names = ctx.everyone.map((c) => c.name);
    await ctx.raw(`/tp ${names[0]} 301.5 -60 300.5`, 300);
    await ctx.raw(`/tp ${names[1]} 303.5 -60 300.5`, 300);
    await ctx.raw(`/tp ${names[2]} 307.5 -60 300.5`, 300);
    await ctx.raw(`/tp ${names[3]} 308.5 -60 300.5`, 300);
    const copied = async (x, block) => (await ctx.raw(`/execute if block ${x} -61 300 minecraft:${block} run tellraw Admin {\"text\":\"COPIED_${x}_${block}\"}`, 500)).some((t) => t.includes(`COPIED_${x}_${block}`));
    assert.ok(await copied(301, 'white_wool'), "le plancher blanc est copié dans l'arène");
    assert.ok(await copied(307, 'blue_wool'), "le plancher bleu est copié dans l'arène");
    const bob = ctx.players.Bob;
    const others = [ctx.admin, ctx.players.Alice, ctx.players.Carol];
    const announce = (c) => c.waitFor('title', (e) => /^Laine (blanche|bleue)$/.test(e.text), { timeout: 30000, label: `annonce du bloc pour ${c.name}` });
    const bobTitle = await announce(bob);
    const colour = /blanche/.test(bobTitle.text) ? 'blanche' : 'bleue';
    const otherTitles = await Promise.all(others.map(announce));
    for (const t of otherTitles) {
      assert.equal(t.text, bobTitle.text, 'le même bloc pour tous');
      const gap = t.t - bobTitle.t;
      assert.ok(gap >= 600 && gap <= 2200, `les autres reçoivent l'annonce environ 1 s après l'intrus (écart ${gap} ms)`);
    }

    // 4. La barre d'inventaire est remplie du bloc annoncé, pour tous.
    for (const c of ctx.everyone) {
      await c.waitUntil(() => [0, 1, 2, 3, 4, 5, 6, 7, 8].every((i) => c.hotbar(i) === ITEM[colour]), { label: `barre de ${c.name} remplie de ${ITEM[colour]}` });
    }

    // 4 bis. Chacun tient son bloc, mais les autres joueurs voient une main vide (sinon l'intrus se trahirait).
    // On laisse le temps aux paquets d'équipement d'arriver (sinon l'assertion passerait à vide), et on vérifie que
    // chaque joueur, lui, voit bien son propre bloc en main.
    await new Promise((resolve) => setTimeout(resolve, 2000));
    for (const c of ctx.everyone) assert.equal(c.hotbar(0), ITEM[colour], `${c.name} voit son propre bloc`);
    for (const viewer of ctx.everyone) {
      for (const holder of ctx.everyone) {
        if (viewer === holder) continue;
        await viewer.waitUntil(() => viewer.entityOf(holder.name), { label: `${viewer.name} voit ${holder.name}` });
        assert.equal(viewer.seesHeldItem(holder.name), null, `${viewer.name} ne doit pas voir le bloc que tient ${holder.name}`);
      }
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

    // 7. On arrête l'épreuve : arène d'herbe remise à neuf, plancher intact, barres rendues, modes de jeu rendus.
    await ctx.cmd('skip', 500);
    await ctx.waitPhase('VOTE', 15000);
    assert.ok(await check(301, 'grass_block'), "l'arène est revenue à l'herbe d'origine (moitié blanche)");
    assert.ok(await check(307, 'grass_block'), "l'arène est revenue à l'herbe d'origine (moitié bleue)");
    assert.ok(await check(320, 'white_wool') && await check(325, 'blue_wool'), 'le plancher posé ailleurs est intact');
    for (const c of ctx.everyone) {
      await c.waitUntil(() => c.hotbar(0) === before.get(c), { label: `barre de ${c.name} rendue` });
    }
    for (const c of onGone) await c.waitUntil(() => c.gameMode() !== 'spectator', { label: `${c.name} retrouve son mode de jeu` });
    await ctx.cmd('stop', 500);

    // 8. Pas de trace : points retirés et plancher d'origine remis.
    await ctx.raw('/fill 320 -61 300 329 -61 304 minecraft:grass_block', 800);
    await ctx.placeAt(302.5, Y, 302.5, `point retirer ${game} bonbloc_spawn`);
    await ctx.placeAt(300.5, Y, 300.5, `point retirer ${game} arene_coin`);
    await ctx.placeAt(309.5, Y, 304.5, `point retirer ${game} arene_coin`);
    await ctx.placeAt(320.5, Y, 300.5, `point retirer ${game} plancher1_coin`);
    await ctx.placeAt(329.5, Y, 304.5, `point retirer ${game} plancher1_coin`);
    await ctx.placeAt(310.5, Y, 306.5, `point retirer ${game} spectateur`);
    lines = (await ctx.cmd('point liste bon_bloc')).join(' | ');
    assert.match(lines, /Arène : coin du sol 0\/2/, lines);
  },
};
