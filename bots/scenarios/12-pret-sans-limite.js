'use strict';
// « Prêt » sans délai maximum : si quelqu'un n'est pas prêt, l'épreuve attend, même au-delà de l'ancien délai de 60 s.
const assert = require('node:assert/strict');

module.exports = {
  name: 'Sans « prêt » de tout le monde, l\'épreuve attend indéfiniment (plus de délai de 60 s)',
  timeout: 150000,
  async run(ctx) {
    await ctx.cmd('start', 300);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 400);
    await ctx.cmd('skip', 400); // attribution de l'intrus : /skip ne la saute plus, un 2e passe à la roue
    await ctx.cmd('skip', 400);
    await ctx.waitPhase('BRIEFING', 10000);
    const alice = ctx.players.Alice;
    alice.bot.setQuickBarSlot(4);
    alice.bot.activateItem(); // un seul joueur est prêt
    await alice.waitUntil(() => alice.hotbar(4) === 'lime_concrete', { label: 'Alice prête' });
    const mark = ctx.admin.mark();
    await new Promise((r) => setTimeout(r, 70000)); // plus que l'ancien délai de 60 s
    await ctx.waitPhase('BRIEFING', 5000);
    assert.equal(ctx.admin.texts('chat', mark).filter((t) => t.includes('Temps écoulé')).length, 0, 'plus de « temps écoulé »');
    assert.ok(['lime_concrete', 'red_concrete'].includes(alice.hotbar(4)), 'les objets « prêt » sont toujours là');
    await ctx.cmd('stop', 300);
  },
};
