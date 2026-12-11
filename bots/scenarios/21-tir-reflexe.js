'use strict';
// Tir réflexe : on pose l'arène (15 coussins du pas de tir, l'apparition de la cible en hauteur, sa trappe au sol, un spectateur), puis on lance l'épreuve avec Bob intrus. Vérifie : arène complète,
// arbalète en case 1 pour tous, barre d'action du rang, avertissement de l'intrus, cibles qui apparaissent (zombie villageois
// ou villageois) qui tombe puis disparaît par la trappe, un tir d'Alice qui rapporte ou coûte des points, puis tout remis à neuf.
// Les bots n'envoient aucun mouvement : Alice est placée et orientée par /tp ... facing.
const assert = require('node:assert/strict');
const { sleep } = require('../lib/client');

const Y = -60;
const SPAWN = [210.5, Y + 4, 210.5]; // l'apparition, en hauteur
const TRAP = [210.5, Y, 210.5]; // la trappe, au sol : la cible atterrit dessus

module.exports = {
  name: 'Tir réflexe : arbalète, cibles, trappe, tir d\'Alice, tout remis à neuf',
  timeout: 240000,
  async run(ctx) {
    const game = 'tir_reflexe';
    const alice = ctx.players.Alice;
    const bob = ctx.players.Bob;
    // 1. Le décor : 15 coussins sur une ligne, 4 emplacements (la position de la cible), le spectateur.
    for (let i = 0; i < 15; i++) await ctx.placeAt(200.5 + i, Y, 200.5, `point poser ${game} coussin`);
    let lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /✘ Tir réflexe/, lines);
    await ctx.raw('/setblock 210 -61 210 minecraft:oak_trapdoor[half=bottom,open=false]', 500);
    await ctx.placeAt(...SPAWN, `point poser ${game} cible_apparition`);
    await ctx.placeAt(...TRAP, `point poser ${game} cible_trappe`);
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
    for (const c of ctx.everyone) assert.notEqual(c.hotbar(0), 'crossbow', `${c.name} n'a pas encore l'arbalète avant le départ`);
    // 3. À l'arrivée : avertissement affiché au seul intrus, pas encore d'arbalète (elle arrive après le « prêt »).
    await bob.waitFor('actionbar', (e) => e.text.includes("Un son t'avertit avant chaque villageois"), { label: 'avertissement de Bob', timeout: 20000 });
    await ctx.cmd('skip', 300);
    await ctx.waitPhase('RUNNING', 10000);
    for (const c of ctx.everyone) await c.waitUntil(() => c.hotbar(0) === 'crossbow', { label: `arbalète de ${c.name} au départ`, timeout: 20000 });
    await alice.waitFor('actionbar', (e) => /1er \/ 4 · 0 points/.test(e.text), { label: 'rang et points d\'Alice', timeout: 15000 });

    // Chaque joueur est assis sur un siège invisible (il ne peut pas se relever).
    for (const c of ctx.everyone) {
      const seated = (await ctx.raw(`/execute as ${c.name} on vehicle if entity @s[tag=intrus_siege] run tellraw Admin {\"text\":\"SEATED_${c.name}\"}`, 500)).some((t) => t.includes(`SEATED_${c.name}`));
      assert.ok(seated, `${c.name} est assis sur son coussin`);
    }

    // 4. Une cible apparaît (zombie villageois ou villageois), puis la trappe s'ouvre.
    const exists = async (selector, word) => (await ctx.raw(`/execute if entity @e[type=${selector}] run tellraw Admin {\"text\":\"${word}\"}`, 450)).some((t) => t.includes(word));
    let seen = false;
    for (let i = 0; i < 40 && !seen; i++) seen = (await exists('minecraft:zombie_villager', 'ZV_HERE')) || (await exists('minecraft:villager', 'V_HERE'));
    assert.ok(seen, 'une cible est apparue');
    // Au bout de 4 s la trappe s'ouvre, la cible disparaît une seconde plus tard.
    const trapOpen = async () => (await ctx.raw('/execute if block 210 -61 210 minecraft:oak_trapdoor[open=true] run tellraw Admin {\"text\":\"TRAP_OPEN\"}', 450)).some((t) => t.includes('TRAP_OPEN'));
    let opened = false;
    for (let i = 0; i < 20 && !opened; i++) opened = await trapOpen();
    assert.ok(opened, "la trappe s'ouvre à la fin de la présence de la cible");

    // 5. Alice tire : placée à 10 blocs de la cible, orientée vers elle. Que la flèche touche ou rate, ses points changent.
    await ctx.raw(`/tp Alice 210.5 -60 200.5 facing 210.5 -59.2 210.5`, 400);
    alice.bot.setQuickBarSlot(0);
    await sleep(300);
    const mark = alice.mark();
    alice.bot.activateItem();
    const shot = await alice.waitFor('title', (e) => /^[+−]\d+$/.test(e.text), { since: mark, timeout: 15000, label: 'titre de points après le tir d\'Alice' });
    assert.match(shot.text, /^[+−](5|10)$/, `le tir d'Alice : ${shot.text}`);

    // 6. On arrête : arbalète rendue, cibles retirées.
    await ctx.cmd('skip', 500);
    await ctx.waitPhase('VOTE', 15000);
    for (const c of ctx.everyone) await c.waitUntil(() => c.hotbar(0) === before.get(c), { label: `barre de ${c.name} rendue`, timeout: 15000 });
    await sleep(500);
    assert.ok(!(await trapOpen()), 'trappe refermée');
    await sleep(500);
    assert.ok(!(await exists('minecraft:zombie_villager', 'ZV_LEFT')) && !(await exists('minecraft:villager', 'V_LEFT')), 'plus aucune cible');
    await ctx.cmd('stop', 500);

    // 7. Pas de trace.
    for (let i = 0; i < 15; i++) await ctx.placeAt(200.5 + i, Y, 200.5, `point retirer ${game} coussin`);
    await ctx.placeAt(...SPAWN, `point retirer ${game} cible_apparition`);
    await ctx.placeAt(...TRAP, `point retirer ${game} cible_trappe`);
    await ctx.raw('/setblock 210 -61 210 minecraft:grass_block', 500);
    await ctx.placeAt(230.5, Y, 200.5, `point retirer ${game} spectateur`);
    lines = (await ctx.cmd(`point liste ${game}`)).join(' | ');
    assert.match(lines, /Coussin du pas de tir \(bloc\) 0\/15/, lines);
  },
};
