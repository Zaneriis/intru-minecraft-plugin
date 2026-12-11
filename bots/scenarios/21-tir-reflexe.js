'use strict';
// Tir réflexe : on pose l'arène (15 places du pas de tir, 4 emplacements de cibles confondus en un seul point pour que le
// scénario sache où viser, une trappe, un spectateur), puis on lance l'épreuve avec Bob intrus. Vérifie : arène complète,
// arbalète en case 1 pour tous, barre d'action du rang, avertissement de l'intrus, cibles qui apparaissent (zombie villageois
// ou villageois), trappe qui s'ouvre puis se referme, un tir d'Alice qui rapporte ou coûte des points, puis tout remis à neuf.
// Les bots n'envoient aucun mouvement : Alice est placée et orientée par /tp ... facing.
const assert = require('node:assert/strict');
const { sleep } = require('../lib/client');

const Y = -60;
const SPAWN = [210.5, Y, 210.5]; // apparition, sortie et trappe sont confondus : la cible est au sol et visible aussitôt

module.exports = {
  name: 'Tir réflexe : arbalète, cibles, trappe, tir d\'Alice, tout remis à neuf',
  timeout: 240000,
  async run(ctx) {
    const game = 'tir_reflexe';
    const alice = ctx.players.Alice;
    const bob = ctx.players.Bob;
    // 1. Le décor : 15 places sur une ligne, 4 emplacements (le même point), une trappe au sol, le spectateur.
    await ctx.raw('/setblock 210 -61 210 minecraft:oak_trapdoor[half=bottom,open=false]', 500);
    for (let i = 0; i < 15; i++) await ctx.placeAt(200.5 + i, Y, 200.5, `point poser ${game} spawn`);
    let lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /✘ Tir réflexe/, lines);
    for (const type of ['cible_spawn', 'cible_sortie', 'cible_trappe']) {
      for (let i = 0; i < 4; i++) await ctx.placeAt(...SPAWN, `point poser ${game} ${type}`);
    }
    await ctx.placeAt(230.5, Y, 200.5, `point poser ${game} spectateur`);
    lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /✔ Tir réflexe/, lines);

    // 2. Lancement : Bob est l'intrus ; conseil, roue et règles passés pour arriver à l'épreuve.
    const before = new Map(ctx.everyone.map((c) => [c, c.hotbar(0)]));
    const answer = (await ctx.cmd(`tester ${game} intrus Bob`, 500)).join(' | ');
    assert.match(answer, /Intrus imposé : Bob/, answer);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 300);
    await ctx.cmd('skip', 300);
    await ctx.waitPhase('BRIEFING', 10000);
    // 3. À l'arrivée : arbalète en case 1 pour tous, avertissement affiché au seul intrus.
    for (const c of ctx.everyone) await c.waitUntil(() => c.hotbar(0) === 'crossbow', { label: `arbalète de ${c.name}`, timeout: 20000 });
    await bob.waitFor('actionbar', (e) => e.text.includes("Un son t'avertit avant chaque villageois"), { label: 'avertissement de Bob', timeout: 20000 });
    await ctx.cmd('skip', 300);
    await ctx.waitPhase('RUNNING', 10000);
    await alice.waitFor('actionbar', (e) => /1er \/ 4 · 0 points/.test(e.text), { label: 'rang et points d\'Alice', timeout: 15000 });

    // 4. Une cible apparaît (zombie villageois ou villageois), la trappe s'ouvre, puis elle se referme.
    const exists = async (selector, word) => (await ctx.raw(`/execute if entity @e[type=${selector}] run tellraw Admin {\"text\":\"${word}\"}`, 450)).some((t) => t.includes(word));
    let seen = false;
    for (let i = 0; i < 40 && !seen; i++) seen = (await exists('minecraft:zombie_villager', 'ZV_HERE')) || (await exists('minecraft:villager', 'V_HERE'));
    assert.ok(seen, 'une cible est apparue');
    const trapOpen = async () => (await ctx.raw('/execute if block 210 -61 210 minecraft:oak_trapdoor[open=true] run tellraw Admin {\"text\":\"TRAP_OPEN\"}', 450)).some((t) => t.includes('TRAP_OPEN'));
    let opened = false;
    for (let i = 0; i < 20 && !opened; i++) opened = await trapOpen();
    assert.ok(opened, 'la trappe s\'ouvre à la fin de la présence de la cible');

    // 5. Alice tire : placée à 10 blocs de la cible, orientée vers elle. Que la flèche touche ou rate, ses points changent.
    await ctx.raw(`/tp Alice 210.5 -60 200.5 facing 210.5 -59.2 210.5`, 400);
    alice.bot.setQuickBarSlot(0);
    await sleep(300);
    const mark = alice.mark();
    alice.bot.activateItem();
    const shot = await alice.waitFor('title', (e) => /^[+−]\d+$/.test(e.text), { since: mark, timeout: 15000, label: 'titre de points après le tir d\'Alice' });
    assert.match(shot.text, /^[+−](5|10)$/, `le tir d'Alice : ${shot.text}`);

    // 6. On arrête : arbalète rendue, cibles retirées, trappe revenue à son état d'origine.
    await ctx.cmd('skip', 500);
    await ctx.waitPhase('VOTE', 15000);
    for (const c of ctx.everyone) await c.waitUntil(() => c.hotbar(0) === before.get(c), { label: `barre de ${c.name} rendue`, timeout: 15000 });
    await sleep(500);
    assert.ok(!(await exists('minecraft:zombie_villager', 'ZV_LEFT')) && !(await exists('minecraft:villager', 'V_LEFT')), 'plus aucune cible');
    assert.ok(!(await trapOpen()), 'trappe refermée');
    await ctx.cmd('stop', 500);

    // 7. Pas de trace.
    await ctx.raw('/setblock 210 -61 210 minecraft:grass_block', 500);
    for (let i = 0; i < 15; i++) await ctx.placeAt(200.5 + i, Y, 200.5, `point retirer ${game} spawn`);
    for (const type of ['cible_spawn', 'cible_sortie', 'cible_trappe']) {
      for (let i = 0; i < 4; i++) await ctx.placeAt(...SPAWN, `point retirer ${game} ${type}`);
    }
    await ctx.placeAt(230.5, Y, 200.5, `point retirer ${game} spectateur`);
    lines = (await ctx.cmd(`point liste ${game}`)).join(' | ');
    assert.match(lines, /Place du pas de tir 0\/15/, lines);
  },
};
