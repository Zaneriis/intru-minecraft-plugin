'use strict';
// PR 3 : une partie de 3 manches (une épreuve différente par manche), /intrus skip et status qui enchaînent les
// étapes, classement de chaque épreuve, classement final et vainqueur dans le chat. Un seul intrus par manche
// reçoit le message « Tu es l'intrus ! ».
const assert = require('node:assert/strict');

module.exports = {
  name: 'Partie de 3 manches : épreuves différentes, un intrus par manche, classements dans le chat',
  timeout: 240000,
  async run(ctx) {
    const from = new Map(ctx.everyone.map((c) => [c, c.mark()]));
    await ctx.cmd('config rounds 3');
    await ctx.cmd('start', 300);
    const games = [];
    for (let round = 1; round <= 3; round++) {
      await ctx.waitStatus(new RegExp(`Manche ${round}/3, étape COUNCIL`), 30000);
      await ctx.cmd('skip', 300); // rôle puis roue
      await ctx.cmd('skip', 300); // attribution de l'intrus : /skip ne la saute plus, un 2e passe à la roue
      await ctx.waitStatus(/étape WHEEL/, 5000);
      await ctx.cmd('skip', 300); // arrivée sur l'épreuve (le tirage est annoncé à l'arrêt de la roue, ou au skip)
      await ctx.waitPhase('BRIEFING', 10000);
      const wheel = ctx.admin.texts('chat', from.get(ctx.admin)).filter((t) => t.includes('la roue s\'arrête sur')).pop();
      games.push(/« (.+?) »/.exec(wheel)[1]);
      await ctx.cmd('skip', 300); // l'épreuve démarre
      await ctx.waitPhase('VOTE', 20000);
      await ctx.cmd('skip', 300); // on passe le vote
    }
    assert.equal(new Set(games).size, 3, `une épreuve différente par manche : ${games}`);

    await ctx.waitNoGame(30000);
    const said = ctx.admin.texts('chat', from.get(ctx.admin)).join(' | ');
    for (const round of [1, 2, 3]) assert.ok(said.includes(`Manche ${round}/3`), `manche ${round} jamais annoncée : ${said}`);
    assert.equal((said.match(/Classement de l'épreuve/g) || []).length, 3, 'un classement par épreuve');
    assert.match(said, /Classement final/);
    assert.match(said, /Vainqueur : /);

    // Un seul intrus par manche, qui est le seul à recevoir le message.
    const roleMessages = ctx.everyone.map((c) => c.texts('chat', from.get(c)).filter((t) => t.includes("Tu es l'intrus !")).length);
    assert.equal(roleMessages.reduce((a, b) => a + b, 0), 3, `3 messages de rôle au total, reçu ${roleMessages}`);

    await ctx.cmd('config rounds 1');
  },
};
