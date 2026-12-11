'use strict';
// PR 3 : /intrus setintrus change l'intrus (qui reçoit le message), /intrus stop ne laisse plus rien partir,
// /intrus force lance une épreuve seule.
const assert = require('node:assert/strict');
const { sleep } = require('../lib/client');

module.exports = {
  name: '/intrus setintrus, /intrus stop (plus aucun message ensuite) et /intrus force',
  timeout: 120000,
  async run(ctx) {
    const from = new Map(ctx.everyone.map((c) => [c, c.mark()]));
    await ctx.cmd('start', 300);
    const status = await ctx.waitPhase('COUNCIL');
    const current = /intrus : (\w+)/.exec(status)[1];
    const target = ctx.players.Bob.name === current ? ctx.players.Alice : ctx.players.Bob;

    // Le nouvel intrus est annoncé à lui seul, une seule fois, quand le rôle est révélé.
    const reply = (await ctx.cmd(`setintrus ${target.name}`)).join(' | ');
    assert.match(reply, /1 intrus imposé/, reply);
    assert.match(await ctx.status(), new RegExp(`intrus : ${target.name}`));
    await ctx.cmd('skip', 500);
    const got = (c) => c.texts('chat', from.get(c)).filter((t) => t.includes("Tu es l'intrus !")).length;
    assert.equal(got(target), 1, `${target.name} doit recevoir le message une fois`);
    for (const c of ctx.everyone.filter((x) => x !== target)) assert.equal(got(c), 0, `${c.name} ne doit rien recevoir`);

    // Un setintrus sur un joueur qui ne joue pas est refusé.
    assert.match((await ctx.cmd('setintrus Inconnu')).join(' | '), /introuvable/);

    // Stop : tout s'arrête, plus aucun message ni affichage ensuite.
    await ctx.cmd('stop', 800);
    await sleep(500);
    const after = new Map(ctx.everyone.map((c) => [c, c.mark()]));
    await sleep(4000);
    for (const c of ctx.everyone) {
      for (const kind of ['chat', 'title', 'subtitle', 'bossbar_add']) {
        assert.equal(c.all(kind, after.get(c)).length, 0, `${c.name} a reçu un « ${kind} » après /intrus stop`);
      }
    }
    assert.match(await ctx.status(), /Aucune partie/);

    // Force : une épreuve seule, sans roue de tirage au sort entre plusieurs.
    const forced = (await ctx.cmd('force test-a', 500)).join(' | ');
    assert.match(forced, /lancée seule/, forced);
    assert.match(await ctx.status(), /Manche 1\/1/);
    await ctx.cmd('skip', 400); // le présentateur est passé
    await ctx.cmd('skip', 400); // attribution de l'intrus : /skip ne la saute plus, un 2e passe à la roue
    await ctx.waitPhase('WHEEL', 20000);
    assert.ok(ctx.admin.texts('chat').some((t) => t.includes('Épreuve factice A')), "la roue doit s'arrêter sur test-a");
    await ctx.cmd('stop', 300);
  },
};
