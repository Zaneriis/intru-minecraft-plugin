'use strict';
const assert = require('node:assert/strict');

module.exports = {
  name: 'Un spectateur passe en gamemode spectateur et en revient',
  async run(ctx) {
    const carol = ctx.players.Carol;
    await ctx.cmd('spectateur Carol');
    await carol.waitUntil(() => carol.gameMode() === 'spectator', { label: 'Carol en spectateur' });
    const lines = (await ctx.cmd('liste')).join(' | ');
    assert.match(lines, /Joueurs \(3\)/, lines);
    assert.match(lines, /Spectateurs \(1\)/, lines);
    await ctx.cmd('joueur Carol');
    await carol.waitUntil(() => carol.gameMode() === 'survival', { label: 'Carol de retour en survie' });
  },
};
