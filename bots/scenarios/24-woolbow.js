'use strict';
// Woolbow : on pose l'arène (15 spawns, une zone de ballons de 1 bloc de côté posée avec deux coins, un spectateur), puis on lance
// l'épreuve avec Bob intrus. Vérifie : arène complète, arc en case 1 pour tous au départ (pas avant), avertissement de
// l'intrus, un ballon (entité d'affichage) apparaît dans la zone, un tir d'Alice l'éclate et rapporte « +N » ou « Malus », puis tout
// est remis à neuf (arc rendu, plus aucun ballon). La zone d'un bloc de côté place le ballon toujours au même endroit.
// Les bots n'envoient aucun mouvement : Alice est placée et orientée par /tp ... facing.
const assert = require('node:assert/strict');
const { sleep } = require('../lib/client');

const Y = -60;
const CORNER_A = [310.5, Y + 2, 310.5];
const CORNER_B = [311.5, Y + 3, 311.5];
// Centre du ballon : au milieu de la zone, à y = Y + 2,5.
const CENTER = [311, Y + 2.5, 311];

module.exports = {
  name: 'Woolbow : arc, ballon dans la zone, tir d\'Alice, tout remis à neuf',
  timeout: 240000,
  async run(ctx) {
    const game = 'woolbow';
    const alice = ctx.players.Alice;
    const bob = ctx.players.Bob;
    // 1. Le décor : 15 spawns sur une ligne, le spectateur, puis la zone des ballons.
    for (let i = 0; i < 15; i++) await ctx.placeAt(300.5 + i, Y, 295.5, `point poser ${game} spawn`);
    await ctx.placeAt(330.5, Y, 295.5, `point poser ${game} spectateur`);
    let lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /✘ Woolbow/, `la zone manque : ${lines}`);
    await ctx.placeAt(...CORNER_A, `point poser ${game} ballons_coin`);
    await ctx.placeAt(...CORNER_B, `point poser ${game} ballons_coin`);
    lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /✔ Woolbow/, lines);

    // 2. Lancement : Bob est l'intrus ; conseil, roue et règles passés pour arriver à l'épreuve.
    const before = new Map(ctx.everyone.map((c) => [c, c.hotbar(0)]));
    const answer = (await ctx.cmd(`tester ${game} intrus Bob`, 500)).join(' | ');
    assert.match(answer, /Intrus imposé : Bob/, answer);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 300);
    await ctx.cmd('skip', 300);
    await ctx.waitPhase('BRIEFING', 10000);
    for (const c of ctx.everyone) assert.notEqual(c.hotbar(0), 'bow', `${c.name} n'a pas encore l'arc avant le départ`);
    // 3. À l'arrivée : le pouvoir est affiché au seul intrus.
    await bob.waitFor('actionbar', (e) => e.text.includes('0,5 s avant'), { label: 'pouvoir de Bob', timeout: 20000 });
    await ctx.cmd('skip', 300);
    await ctx.waitPhase('RUNNING', 10000);
    for (const c of ctx.everyone) await c.waitUntil(() => c.hotbar(0) === 'bow', { label: `arc de ${c.name} au départ`, timeout: 20000 });
    await alice.waitFor('actionbar', (e) => /1er \/ 4 · 0 points · manche 1\/3 \(×1\)/.test(e.text), { label: 'rang et points d\'Alice', timeout: 15000 });

    // 4. Un ballon apparaît dans la zone.
    const balloonHere = async () => (await ctx.raw('/execute if entity @e[type=minecraft:item_display,tag=intrus_ballon] run tellraw Admin {\"text\":\"BALLOON_HERE\"}', 450)).some((t) => t.includes('BALLOON_HERE'));
    let seen = false;
    for (let i = 0; i < 30 && !seen; i++) seen = await balloonHere();
    assert.ok(seen, 'un ballon est apparu');

    // 5. Alice tire : placée à 8 blocs, orientée vers le ballon (sa position est lue sur le serveur). La flèche touche : « +N » ou « Malus » selon la couleur.
    const posLines = (await ctx.raw('/data get entity @e[type=minecraft:item_display,tag=intrus_ballon,limit=1] Pos', 500)).join(' | ');
    const pos = /item_display(-?[\d.]+)d(-?[\d.]+)d(-?[\d.]+)d/.exec(posLines);
    assert.ok(pos, `position du ballon illisible : ${posLines}`);
    const [bx, by, bz] = [Number(pos[1]), Number(pos[2]), Number(pos[3])];
    console.log(`    ballon en ${bx} ${by} ${bz} (attendu ${CENTER.join(' ')})`);
    await ctx.raw(`/tp Alice ${bx} ${Y} ${bz - 8} facing ${bx} ${by + 0.3} ${bz}`, 400);
    console.log(`    Alice avant tir : ${(await ctx.raw('/data get entity Alice Rotation', 300)).join(' ')} ${(await ctx.raw('/data get entity Alice Pos', 300)).join(' ')}`);
    alice.bot.setQuickBarSlot(0);
    await sleep(300);
    // Trois essais : tension complète de l'arc (1,3 s), relâchement, puis on attend le titre de points.
    const arrowsInFlight = async () => (await ctx.raw('/execute if entity @e[type=minecraft:arrow] run tellraw Admin {\"text\":\"ARROW_HERE\"}', 300)).some((t) => t.includes('ARROW_HERE'));
    let shot = null;
    for (let attempt = 1; attempt <= 3 && !shot; attempt++) {
      const mark = alice.mark();
      alice.bot.activateItem();
      await sleep(1300);
      alice.bot.deactivateItem();
      const flying = await arrowsInFlight();
      console.log(`    flèche : ${(await ctx.raw('/data get entity @e[type=minecraft:arrow,limit=1,sort=nearest] Pos', 300)).join(' ')} ${(await ctx.raw('/data get entity @e[type=minecraft:arrow,limit=1,sort=nearest] Motion', 300)).join(' ')}`);
      console.log(`    essai ${attempt} : flèche en l'air juste après le relâchement : ${flying}`);
      try {
        shot = await alice.waitFor('title', (e) => /^(\+\d+|Malus)$/.test(e.text), { since: mark, timeout: 5000, label: 'titre de points après le tir d\'Alice' });
      } catch (e) {
        if (attempt === 3) throw e;
      }
    }
    assert.match(shot.text, /^(\+(1|2|3|4|5)|Malus)$/, `le tir d'Alice : ${shot.text}`);

    // 6. On arrête : arc rendu, ballons retirés.
    await ctx.cmd('skip', 500);
    await ctx.waitPhase('VOTE', 15000);
    for (const c of ctx.everyone) await c.waitUntil(() => c.hotbar(0) === before.get(c), { label: `barre de ${c.name} rendue`, timeout: 15000 });
    await sleep(500);
    assert.ok(!(await balloonHere()), 'plus aucun ballon');
    await ctx.cmd('stop', 500);

    // 7. Pas de trace.
    for (let i = 0; i < 15; i++) await ctx.placeAt(300.5 + i, Y, 295.5, `point retirer ${game} spawn`);
    await ctx.placeAt(...CORNER_A, `point retirer ${game} ballons_coin`);
    await ctx.placeAt(...CORNER_B, `point retirer ${game} ballons_coin`);
    await ctx.placeAt(330.5, Y, 295.5, `point retirer ${game} spectateur`);
    lines = (await ctx.cmd(`point liste ${game}`)).join(' | ');
    assert.match(lines, /Zone des ballons : coin 0\/2/, lines);
  },
};
