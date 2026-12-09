'use strict';
// PR 6 : un intrus qui se déconnecte avant le début de l'épreuve est remplacé par un joueur connecté.
const assert = require('node:assert/strict');
const { Client } = require('../lib/client');

module.exports = {
  name: 'Un intrus qui part avant l\'épreuve est remplacé par un joueur connecté',
  timeout: 90000,
  async run(ctx) {
    await ctx.cmd('start', 300);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('setintrus Bob', 400);
    await ctx.cmd('skip', 400); // rôle puis roue
    const bob = ctx.players.Bob;
    await bob.waitFor('chat', (e) => e.text === "Tu es l'intrus !", { label: 'Bob apprend son rôle' });
    const others = [ctx.admin, ctx.players.Alice, ctx.players.Carol];
    const marks = new Map(others.map((c) => [c, c.mark()]));
    const mark = ctx.admin.mark();
    await bob.quit();
    await ctx.admin.waitFor('chat', (e) => e.text.includes("Bob s'est déconnecté"), { since: mark, label: 'départ de Bob' });
    await ctx.cmd('skip', 400); // arrivée sur l'épreuve
    await ctx.waitPhase('BRIEFING', 10000);
    await ctx.cmd('skip', 400); // l'épreuve démarre : l'intrus est annoncé
    const announced = await ctx.admin.waitFor('chat', (e) => e.text.includes("L'intrus de cette manche"), { since: mark, label: "annonce de l'intrus" });
    assert.ok(!announced.text.includes('Bob'), `Bob est parti, un autre est intrus : ${announced.text}`);
    const named = /: (.+?)\./.exec(announced.text)[1];
    const chosen = others.find((c) => c.name === named);
    assert.ok(chosen, `le nouvel intrus est un bot connecté : ${named}`);
    assert.ok(chosen.texts('chat', marks.get(chosen)).includes("Tu es l'intrus !"), 'le remplaçant est prévenu en privé');
    await ctx.waitPhase('VOTE', 15000);
    await ctx.cmd('skip', 400);
    await ctx.waitNoGame(15000);

    const back = await Client.connect('Bob', ctx.opts);
    ctx.players.Bob = back;
    ctx.everyone[ctx.everyone.findIndex((c) => c.name === 'Bob')] = back;
  },
};
