'use strict';
// PR 6 : un intrus qui se déconnecte après l'attribution reste intrus (pas de remplaçant) : l'épreuve l'annonce
// déconnecté et le vote est sauté, sans pénalité.
const assert = require('node:assert/strict');
const { Client } = require('../lib/client');

module.exports = {
  name: 'Un intrus qui part après l\'attribution n\'est pas remplacé : pas de vote',
  timeout: 90000,
  async run(ctx) {
    await ctx.cmd('start', 300);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('setintrus Bob', 400);
    await ctx.cmd('skip', 400); // rôle puis roue
    await ctx.cmd('skip', 400); // attribution de l'intrus : /skip ne la saute plus, un 2e passe à la roue
    const bob = ctx.players.Bob;
    await bob.waitFor('chat', (e) => e.text.includes("Tu es l'intrus !"), { label: 'Bob apprend son rôle' });
    const others = [ctx.admin, ctx.players.Alice, ctx.players.Carol];
    const marks = new Map(others.map((c) => [c, c.mark()]));
    const mark = ctx.admin.mark();
    await bob.quit();
    await ctx.admin.waitFor('chat', (e) => e.text.includes("Bob s'est déconnecté"), { since: mark, label: 'départ de Bob' });
    await ctx.cmd('skip', 400); // arrivée sur l'épreuve
    await ctx.waitPhase('BRIEFING', 10000);
    await ctx.cmd('skip', 400); // l'épreuve démarre
    await ctx.admin.waitFor('chat', (e) => e.text.includes("L'intrus de cette manche : (déconnecté)"), { since: mark, label: 'intrus annoncé déconnecté' });
    await ctx.admin.waitFor('chat', (e) => e.text.includes("L'intrus ne joue pas cette manche : pas de vote"), { since: mark, timeout: 20000, label: 'vote sauté' });
    await ctx.admin.waitFor('chat', (e) => e.text.includes("L'intrus était : Bob"), { since: mark, label: 'révélation' });
    for (const c of others) {
      assert.ok(!c.texts('chat', marks.get(c)).includes("Tu es l'intrus !"), `${c.name} n'est pas devenu intrus`);
      assert.ok(!c.texts('chat', marks.get(c)).some((t) => t.includes('perd') && t.includes('abstention')), 'aucune pénalité');
    }
    await ctx.waitNoGame(20000);

    const back = await Client.connect('Bob', ctx.opts);
    ctx.players.Bob = back;
    ctx.everyone[ctx.everyone.findIndex((c) => c.name === 'Bob')] = back;
  },
};
