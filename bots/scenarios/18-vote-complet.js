'use strict';
// Retouches du vote (retours de Léo) : quand tous les joueurs, l'intrus compris, ont voté, le vote se termine tout de
// suite (1 s plus tard) au lieu d'attendre les 15 s du chrono. (Le pseudo qui reste visible sous la croix ou le check est
// un rendu : il se juge à l'œil.)
const assert = require('node:assert/strict');

module.exports = {
  name: 'Vote : il se termine dès que tout le monde, l\'intrus compris, a voté',
  timeout: 90000,
  async run(ctx) {
    const from = new Map(ctx.everyone.map((c) => [c, c.mark()]));
    await ctx.cmd('start', 300);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 400);
    await ctx.cmd('skip', 400);
    await ctx.waitPhase('BRIEFING', 10000);
    await ctx.cmd('skip', 400);
    const status = await ctx.waitPhase('VOTE', 20000);
    const intrusName = /intrus : (\w+)/.exec(status)[1];
    const intrus = ctx.byName(intrusName);
    const voters = ctx.everyone.filter((x) => x !== intrus);
    for (const x of ctx.everyone) {
      await x.waitFor('chat', (e) => e.text.includes("Qui est l'intrus"), { since: from.get(x), label: 'annonce du vote' });
    }
    await ctx.gatherEveryone();

    const hit = async (attacker, target) => {
      for (let attempt = 1; attempt <= 4; attempt++) {
        const mark = attacker.mark();
        attacker.bot.attack(attacker.entityOf(target.name));
        try {
          await attacker.waitFor('actionbar', (e) => e.text.includes(`Joueur accusé : ${target.name}`), { since: mark, timeout: 1500, label: `vote contre ${target.name}` });
          return;
        } catch (err) {
          if (attempt === 4) throw err;
        }
      }
    };

    // Les innocents votent : tant que l'intrus n'a pas voté, le chrono continue (la fin anticipée ne doit pas le trahir).
    const [a, b, c] = voters;
    await hit(a, intrus);
    await hit(b, intrus);
    await hit(c, intrus);
    await new Promise((r) => setTimeout(r, 2500));
    assert.equal(a.find('subtitle', (e) => e.text.startsWith("L'intrus était"), from.get(a)), undefined, "le vote ne doit pas se terminer avant que l'intrus ait voté");
    // L'intrus vote à son tour : le dépouillement suit dans la seconde.
    const last = Date.now();
    await hit(intrus, a);
    await a.waitFor('subtitle', (e) => e.text === `L'intrus était : ${intrusName}`, { since: from.get(a), timeout: 8000, label: 'révélation rapide' });
    const waited = Date.now() - last;
    assert.ok(waited < 6000, `le vote doit se terminer vite après le dernier vote (attendu ~1 s, mesuré ${waited} ms ; le chrono complet est de 15 s)`);
    await ctx.waitNoGame(30000);
  },
};
