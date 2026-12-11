'use strict';
// Épreuve factice (premiers tests sur serveur) : une partie de 5 manches alors qu'il n'y a que 3 épreuves factices
// (elles se répètent, jamais la même deux fois de suite), l'intrus est annoncé à tout le monde au début de
// l'épreuve, et c'est bien celui qui a reçu « Tu es l'intrus ! ». Le classement est tiré au sort et affiché aussitôt.
const assert = require('node:assert/strict');

const ROUNDS = 5;

module.exports = {
  name: 'Épreuve factice : 5 manches, intrus annoncé à tous, classement tiré au sort affiché',
  timeout: 240000,
  async run(ctx) {
    const from = new Map(ctx.everyone.map((c) => [c, c.mark()]));
    await ctx.cmd('config rounds 5');
    await ctx.cmd('start', 300);
    const games = [];
    for (let round = 1; round <= ROUNDS; round++) {
      await ctx.waitStatus(new RegExp(`Manche ${round}/${ROUNDS}, étape COUNCIL`), 30000);
      await ctx.cmd('skip', 300); // rôle puis roue
      await ctx.cmd('skip', 300); // attribution de l'intrus : /skip ne la saute plus, un 2e passe à la roue
      await ctx.waitStatus(/étape WHEEL/, 5000);
      await ctx.cmd('skip', 300); // arrivée sur l'épreuve (le tirage est annoncé à l'arrêt de la roue, ou au skip)
      await ctx.waitPhase('BRIEFING', 10000);
      const wheel = ctx.admin.texts('chat', from.get(ctx.admin)).filter((t) => t.includes("la roue s'arrête sur")).pop();
      games.push(/« (.+?) »/.exec(wheel)[1]);
      await ctx.cmd('skip', 300); // l'épreuve démarre : l'intrus est annoncé
      await ctx.waitPhase('VOTE', 20000);
      await ctx.cmd('skip', 300); // on passe le vote
    }
    await ctx.waitNoGame(30000);

    assert.equal(games.length, ROUNDS, `${ROUNDS} manches jouées : ${games}`);
    for (let i = 1; i < games.length; i++) assert.notEqual(games[i], games[i - 1], `jamais deux fois la même d'affilée : ${games}`);

    const said = ctx.admin.texts('chat', from.get(ctx.admin));
    const announced = said.map((t) => /\[Épreuve factice\] L'intrus de cette manche : (.+?)\./.exec(t)).filter(Boolean).map((m) => m[1]);
    assert.equal(announced.length, ROUNDS, `une annonce par manche, reçu : ${announced}`);
    assert.equal((said.join(' | ').match(/Classement de l'épreuve/g) || []).length, ROUNDS, 'un classement par manche');

    // Chaque annonce désigne bien celui qui a reçu le message de rôle, et tout le monde l'a lue.
    for (const c of ctx.everyone) {
      const roles = c.texts('chat', from.get(c)).filter((t) => t.includes("Tu es l'intrus !")).length;
      const named = announced.filter((n) => n === c.name).length;
      assert.equal(roles, named, `${c.name} : ${roles} rôle(s) reçu(s) mais annoncé ${named} fois (${announced})`);
      const heard = c.texts('chat', from.get(c)).filter((t) => t.includes("L'intrus de cette manche")).length;
      assert.equal(heard, ROUNDS, `${c.name} doit lire les ${ROUNDS} annonces, lu ${heard}`);
    }
    await ctx.cmd('config rounds 1');
  },
};
