'use strict';
const assert = require('node:assert/strict');

module.exports = {
  name: 'Les joueurs connectés sont inscrits automatiquement (étape 1)',
  async run(ctx) {
    for (const c of ctx.everyone) {
      assert.equal(c.gameMode(), 'survival', `${c.name} devrait être en survie`);
    }
    const lines = (await ctx.cmd('liste')).join(' | ');
    assert.match(lines, /Joueurs \(4\)/, lines);
    for (const name of ['Admin', 'Alice', 'Bob', 'Carol']) {
      assert.ok(lines.includes(name), `${name} absent de la liste : ${lines}`);
    }
    assert.match(lines, /Spectateurs \(0\)/, lines);
    // Le plugin apparaît dans /plugins.
    const plugins = (await ctx.raw('/plugins', 800)).join(' | ');
    assert.match(plugins, /Intrus/, plugins);
  },
};
