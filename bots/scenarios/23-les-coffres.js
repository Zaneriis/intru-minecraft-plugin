'use strict';
// Les coffres de mémoire : on pose l'arène (15 spawns, 60 coffres posés sur de vrais blocs coffre, un point spectateur),
// puis on lance l'épreuve avec Bob intrus. Vérifie : arène complète, mémorisation puis départ, pouvoir de l'intrus annoncé,
// puis arrêt et tout remis à neuf. Le clic droit sur un coffre n'est pas joué (voir plus bas).
// Les bots n'envoient aucun mouvement : on les place avec /tp.
const assert = require('node:assert/strict');

const Y = -60; // les pieds ; le sol est au bloc y = -61
const CHESTS = [];
for (let row = 0; row < 4; row++) {
  for (let col = 0; col < 15; col++) CHESTS.push([400 + 2 * col, 400 + 2 * row]);
}
// Les spawns sont ailleurs, à l'écart des coffres.
const SPAWNS = [];
for (let i = 0; i < 15; i++) SPAWNS.push([380 + i, 420]);

module.exports = {
  name: 'Les coffres de mémoire : arène de 60 coffres, mémorisation, départ, pouvoir de l\'intrus, tout remis à neuf',
  timeout: 300000,
  async run(ctx) {
    const game = 'coffres';
    // 1. Le décor : 60 coffres espacés d'un bloc (jamais de coffre double), des spawns, un point spectateur.
    await ctx.placeAt(401.5, Y, 401.5, 'point liste coffres');
    for (let row = 0; row < 4; row++) {
      await ctx.raw(`/fill 400 -61 ${400 + 2 * row} 429 -61 ${400 + 2 * row} minecraft:grass_block`, 150);
    }
    for (const [x, z] of CHESTS) await ctx.raw(`/setblock ${x} -61 ${z} minecraft:chest`, 60);
    for (const [x, z] of CHESTS.slice(0, 59)) await ctx.placeAt(x + 0.5, Y, z + 0.5, `point poser ${game} coffre`);
    for (const [x, z] of SPAWNS) await ctx.placeAt(x + 0.5, Y, z + 0.5, `point poser ${game} spawn`);
    await ctx.placeAt(401.5, Y, 430.5, `point poser ${game} spectateur`);
    let lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /✘ Les coffres de mémoire/, `59 coffres sur 60 : incomplet. ${lines}`);
    const [lx, lz] = CHESTS[59];
    await ctx.placeAt(lx + 0.5, Y, lz + 0.5, `point poser ${game} coffre`);
    lines = (await ctx.cmd('verifier')).join(' | ');
    assert.match(lines, /✔ Les coffres de mémoire/, lines);

    // 2. Lancement : Bob est l'intrus. Conseil, roue et règles passés, l'épreuve démarre.
    const answer = (await ctx.cmd(`tester ${game} intrus Bob`, 500)).join(' | ');
    assert.match(answer, /Intrus imposé : Bob/, answer);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 300);
    await ctx.cmd('skip', 300);
    await ctx.waitPhase('BRIEFING', 10000);
    await ctx.cmd('skip', 300);
    await ctx.waitPhase('RUNNING', 10000);

    // 3. Mémorisation puis départ, pour tout le monde ; le pouvoir de l'intrus n'est annoncé qu'à lui.
    const bob = ctx.players.Bob;
    for (const c of ctx.everyone) {
      await c.waitFor('title', (e) => e.text === 'Mémorise les coffres', { timeout: 30000, label: `mémorisation pour ${c.name}` });
      await c.waitFor('title', (e) => e.text === 'Ouvre les coffres', { timeout: 15000, label: `départ pour ${c.name}` });
    }
    await bob.waitFor('actionbar', (e) => /Ton pouvoir : vise un coffre/.test(e.text), { timeout: 5000, label: "pouvoir de l'intrus" });

    // 4. Le clic droit sur un coffre n'est pas joué ici : Mineflayer n'a jamais réussi à déclencher l'interaction
    // (block_place traduit par Via) sur ce serveur. Le crochetage est couvert par les tests unitaires (CoffresGameTest)
    // et reste dans la checklist manuelle de la PR. On vérifie seulement que l'épreuve tourne et se laisse arrêter.
    await new Promise((resolve) => setTimeout(resolve, 1500));
    assert.ok(!ctx.admin.find('chat', (e) => /Exception|erreur interne/i.test(e.text)), "aucune erreur dans le chat pendant l'épreuve");

    // 5. On termine l'épreuve : retour au conseil.
    await ctx.cmd('skip', 500);
    await ctx.waitPhase('VOTE', 15000);
    await ctx.cmd('stop', 500);

    // 6. Pas de trace : points retirés, blocs remis à l'herbe.
    for (const [x, z] of CHESTS) await ctx.placeAt(x + 0.5, Y, z + 0.5, `point retirer ${game} coffre`);
    for (const [x, z] of SPAWNS) await ctx.placeAt(x + 0.5, Y, z + 0.5, `point retirer ${game} spawn`);
    await ctx.placeAt(401.5, Y, 430.5, `point retirer ${game} spectateur`);
    for (let row = 0; row < 4; row++) {
      await ctx.raw(`/fill 400 -61 ${400 + 2 * row} 429 -61 ${400 + 2 * row} minecraft:grass_block`, 150);
    }
    lines = (await ctx.cmd(`point liste ${game}`)).join(' | ');
    assert.match(lines, /Coffre 0\/60/, lines);
  },
};
