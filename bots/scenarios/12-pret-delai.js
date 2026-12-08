'use strict';
// PR 4 bis : si quelqu'un ne se met jamais « prêt », l'épreuve démarre quand même au bout de 60 s.
const assert = require('node:assert/strict');

module.exports = {
  name: 'Sans « prêt » de tout le monde, l\'épreuve démarre au bout de 60 s',
  timeout: 150000,
  async run(ctx) {
    await ctx.cmd('start', 300);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 400);
    await ctx.cmd('skip', 400);
    await ctx.waitPhase('BRIEFING', 10000);
    const alice = ctx.players.Alice;
    alice.bot.setQuickBarSlot(4);
    alice.bot.activateItem(); // un seul joueur est prêt
    await alice.waitUntil(() => alice.hotbar(4) === 'lime_concrete', { label: 'Alice prête' });
    const mark = ctx.admin.mark();
    await ctx.admin.waitFor('chat', (e) => e.text.includes('Temps écoulé'), { since: mark, timeout: 75000, label: 'délai de 60 s écoulé' });
    await ctx.waitPhase('RUNNING', 10000);
    assert.equal(ctx.admin.hotbar(4), null, 'objets retirés au départ');
    await ctx.cmd('stop', 300);
  },
};
