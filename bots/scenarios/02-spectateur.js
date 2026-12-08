'use strict';
const assert = require('node:assert/strict');

module.exports = {
  name: 'Un spectateur passe en gamemode spectateur pendant la partie et en revient après',
  async run(ctx) {
    const carol = ctx.players.Carol;
    const from = carol.mark();
    await ctx.cmd('spectateur Carol');
    const lines = (await ctx.cmd('liste')).join(' | ');
    assert.match(lines, /Joueurs \(3\)/, lines);
    assert.match(lines, /Spectateurs \(1\)/, lines);
    // Hors partie, rien ne change pour lui.
    assert.equal(carol.gameMode(), 'survival');

    // Pendant la partie : gamemode spectateur, mais il voit quand même les affichages communs.
    await ctx.cmd('start', 300);
    await carol.waitUntil(() => carol.gameMode() === 'spectator', { label: 'Carol en spectateur au lancement' });
    for (const c of [ctx.admin, ctx.players.Alice, ctx.players.Bob]) {
      assert.equal(c.gameMode(), 'survival', `${c.name} doit rester en survie`);
    }
    await carol.waitFor('bossbar_add', (e) => e.text.includes('Présentation du mode'), {
      since: from,
      label: 'boss bar de présentation vue par le spectateur',
    });

    // Il est téléporté au point spectateur de la salle du conseil, pas à une place de joueur.
    await carol.waitFor('teleport', (e) => e.x === 150.5 && e.z === 100.5, {
      since: from,
      label: 'téléportation au point spectateur du conseil',
    });

    // Fin de partie : il retrouve son mode de jeu.
    await ctx.cmd('stop', 500);
    await carol.waitUntil(() => carol.gameMode() === 'survival', { label: 'Carol de retour en survie' });
  },
};
