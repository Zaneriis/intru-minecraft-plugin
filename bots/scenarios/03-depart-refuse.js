'use strict';
const assert = require('node:assert/strict');

module.exports = {
  name: 'Le lancement est refusé sous 3 joueurs (spectateurs exclus)',
  async run(ctx) {
    const from = new Map(ctx.everyone.map((c) => [c, c.mark()]));
    await ctx.cmd('spectateur Bob');
    await ctx.cmd('spectateur Carol');
    const lines = (await ctx.cmd('start', 800)).join(' | ');
    assert.match(lines, /au moins 3 joueurs/, lines);
    assert.match(await ctx.status(), /Aucune partie/);
    // Rien ne s'est affiché : pas de fondu au noir, pas de boss bar.
    for (const c of ctx.everyone) {
      assert.equal(c.all('bossbar_add', from.get(c)).length, 0, `${c.name} a reçu une boss bar`);
      assert.equal(c.all('title', from.get(c)).length, 0, `${c.name} a reçu un titre`);
    }
  },
};
