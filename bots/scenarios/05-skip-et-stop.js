'use strict';
// Les commandes de debug ne laissent rien traîner : ni objet « prêt », ni indicateur, ni boss bar, ni écran noir.
const assert = require('node:assert/strict');

const FADE = '';
const textDisplays = (c) => Object.values(c.bot.entities).filter((e) => e.name === 'text_display').length;

module.exports = {
  name: '/intrus skip et /intrus stop nettoient l\'écran, la barre et les indicateurs',
  timeout: 90000,
  async run(ctx) {
    const alice = ctx.players.Alice;
    const from = new Map(ctx.everyone.map((c) => [c, c.mark()]));
    await ctx.cmd('start', 300);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 400); // la présentation est passée : rôle, puis roue
    await ctx.cmd('skip', 400); // la roue est passée : arrivée sur l'épreuve
    await ctx.waitPhase('BRIEFING', 10000);
    for (const c of ctx.everyone) {
      await c.waitUntil(() => c.hotbar(4) === 'red_concrete', { label: `objet « pas prêt » de ${c.name}` });
    }
    await alice.waitUntil(() => textDisplays(alice) >= 3, { label: 'indicateurs visibles' });

    // /intrus stop en plein « prêt » : tout est retiré.
    await ctx.cmd('stop', 500);
    for (const c of ctx.everyone) {
      await c.waitUntil(() => c.hotbar(4) === null, { label: `objet « prêt » retiré de ${c.name}` });
      const added = c.all('bossbar_add', from.get(c)).length;
      const removed = c.all('bossbar_remove', from.get(c)).length;
      assert.equal(removed, added, `${c.name} : boss bar restée affichée (${added} ajoutées, ${removed} retirées)`);
    }
    await alice.waitUntil(() => textDisplays(alice) === 0, { label: 'indicateurs retirés' });

    // Un skip pendant le « prêt » lance l'épreuve tout de suite.
    await ctx.cmd('start', 300);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 400);
    await ctx.cmd('skip', 400);
    await ctx.waitPhase('BRIEFING', 10000);
    await ctx.cmd('skip', 400);
    await ctx.waitPhase('RUNNING', 5000);
    for (const c of ctx.everyone) {
      await c.waitUntil(() => c.hotbar(4) === null, { label: `objet « prêt » retiré de ${c.name}` });
      assert.ok(c.all('title', from.get(c)).some((e) => e.text.includes(FADE)), `${c.name} a bien vu un fondu`);
    }
    await ctx.cmd('stop', 500);
  },
};
