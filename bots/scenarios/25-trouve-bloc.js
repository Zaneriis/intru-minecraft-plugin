'use strict';
// Trouve ton bloc : on pose l'arène (15 spawns d'attente, 3 rangées de 15 blocs avec premier bloc, dernier bloc et place,
// un point spectateur), puis on lance l'épreuve avec Bob intrus. Vérifie : arène incomplète puis complète, titre d'arrivée
// avec la couleur de chacun, pouvoir de l'intrus annoncé à lui seul, un seul joueur « À toi ! », plateau de terracotta jaune vernissée au centre pour
// les 4 joueurs (les blocs en trop sont retirés), puis arrêt et plateau remis à neuf. Le clic gauche sur un bloc n'est pas
// joué ici (les bots n'envoient aucun paquet de creusement fiable via Via) : il est couvert par TrouveBlocGameTest.
const assert = require('node:assert/strict');

const Y = -60; // les pieds ; le sol est au bloc y = -61
const ROWS = [500, 502, 504]; // z de chaque rangée ; les blocs vont de x = 500 à x = 514
const SPAWNS = [];
for (let i = 0; i < 15; i++) SPAWNS.push([500 + i, 490]);

module.exports = {
  name: 'Trouve ton bloc : arène de 3 rangées, couleurs, tour du premier joueur, terracotta jaune au centre puis remis à neuf',
  timeout: 300000,
  async run(ctx) {
    const game = 'trouve_bloc';
    const TERRA = 'yellow_glazed_terracotta';
    // Réessaie quelques fois : la réponse du serveur peut arriver après le délai quand la CI est chargée.
    const blockIs = async (x, z, block) => {
      const key = `TB_${x}_${z}_${block}`;
      for (let attempt = 0; attempt < 4; attempt++) {
        const lines = await ctx.raw(`/execute if block ${x} -61 ${z} minecraft:${block} run tellraw Admin {"text":"${key}"}`, 500);
        if (lines.some((t) => t.includes(key))) return true;
      }
      return false;
    };
    try {
      // 1. Le décor : trois rangées de terracotta jaune vernissée, des spawns, un point spectateur. Admin va d'abord sur place : /fill échoue
      // dans un chunk non chargé (le scénario précédent se joue loin d'ici).
      await ctx.raw('/tp Admin 507.5 -60 500.5', 1500);
      for (const z of ROWS) await ctx.raw(`/fill 500 -61 ${z} 514 -61 ${z} minecraft:yellow_glazed_terracotta`, 150);
      for (const [x, z] of SPAWNS) await ctx.placeAt(x + 0.5, Y, z + 0.5, `point poser ${game} spawn`);
      await ctx.placeAt(500.5, Y, 480.5, `point poser ${game} spectateur`);
      for (let i = 0; i < ROWS.length; i++) {
        const r = i + 1;
        await ctx.placeAt(500.5, Y, ROWS[i] + 0.5, `point poser ${game} rangee${r}_debut`);
        if (r < 3) await ctx.placeAt(514.5, Y, ROWS[i] + 0.5, `point poser ${game} rangee${r}_fin`);
        await ctx.placeAt(507.5, Y, ROWS[i] + 1.5, `point poser ${game} rangee${r}_place`);
      }
      let lines = (await ctx.cmd('verifier')).join(' | ');
      assert.match(lines, /✘ Trouve ton bloc/, `la rangée 3 n'a pas son dernier bloc : incomplet. ${lines}`);
      await ctx.placeAt(514.5, Y, ROWS[2] + 0.5, `point poser ${game} rangee3_fin`);
      lines = (await ctx.cmd('verifier')).join(' | ');
      assert.match(lines, /✔ Trouve ton bloc/, lines);

      // 2. Lancement : Bob est l'intrus. Conseil, roue et règles passés, l'épreuve démarre.
      const answer = (await ctx.cmd(`tester ${game} intrus Bob`, 500)).join(' | ');
      assert.match(answer, /Intrus imposé : Bob/, answer);
      await ctx.waitPhase('COUNCIL');
      await ctx.cmd('skip', 300);
      await ctx.cmd('skip', 300);
      await ctx.waitPhase('BRIEFING', 10000);
      await ctx.cmd('skip', 300);
      await ctx.waitPhase('RUNNING', 10000);

      // 3. Arrivée : chacun reçoit son titre avec sa couleur ; seul l'intrus apprend son pouvoir.
      for (const c of ctx.everyone) {
        await c.waitFor('title', (e) => e.text === 'Trouve ton bloc', { timeout: 30000, label: `titre d'arrivée pour ${c.name}` });
        await c.waitFor('subtitle', (e) => /^Ta couleur : ■ /.test(e.text), { timeout: 5000, label: `couleur de ${c.name}` });
      }
      await ctx.players.Bob.waitFor('actionbar', (e) => /un son t'avertit quand tu vises ton bloc/.test(e.text), { timeout: 5000, label: "pouvoir de l'intrus" });
      for (const c of ctx.everyone.filter((p) => p.name !== 'Bob')) {
        assert.ok(!c.find('actionbar', (e) => /un son t'avertit/.test(e.text)), `${c.name} n'est pas l'intrus`);
      }

      // 4. Le premier tour démarre après le titre d'arrivée : un seul joueur est appelé.
      await new Promise((resolve) => setTimeout(resolve, 4500));
      const called = ctx.everyone.filter((c) => c.find('title', (e) => e.text === 'À toi !'));
      assert.equal(called.length, 1, `un seul joueur est appelé : ${called.map((c) => c.name)}`);

      // 5. Plateau : 4 joueurs sur des rangées de 15, donc les 4 blocs du centre (positions 6 à 9, x = 505 à 508) sont de la
      // terracotta jaune vernissée, tous les autres sont retirés.
      for (const z of ROWS) {
        assert.ok(await blockIs(505, z, TERRA), `bloc central 1 de la rangée z=${z}`);
        assert.ok(await blockIs(508, z, TERRA), `bloc central 4 de la rangée z=${z}`);
        assert.ok(await blockIs(504, z, 'air'), `bloc voisin à gauche de la rangée z=${z} retiré`);
        assert.ok(await blockIs(509, z, 'air'), `bloc voisin à droite de la rangée z=${z} retiré`);
        assert.ok(await blockIs(500, z, 'air'), `premier bloc de la rangée z=${z} retiré`);
        assert.ok(await blockIs(514, z, 'air'), `dernier bloc de la rangée z=${z} retiré`);
      }
      assert.ok(!ctx.admin.find('chat', (e) => /Exception|erreur interne/i.test(e.text)), "aucune erreur dans le chat pendant l'épreuve");

      // 6. On termine l'épreuve : le plateau est remis tel qu'il était.
      await ctx.cmd('skip', 500);
      await ctx.waitPhase('VOTE', 15000);
      await ctx.cmd('stop', 500);
      for (const z of ROWS) {
        assert.ok(await blockIs(500, z, TERRA), `premier bloc de la rangée z=${z} remis`);
        assert.ok(await blockIs(504, z, TERRA), `bloc 5 de la rangée z=${z} remis`);
        assert.ok(await blockIs(514, z, TERRA), `dernier bloc de la rangée z=${z} remis`);
      }
    } finally {
      // Pas de trace : points retirés, blocs remis à l'herbe.
      await ctx.raw('/tp Admin 507.5 -60 500.5', 1000);
      try {
        await ctx.cmd('stop', 300);
      } catch (e) {
        // aucune partie à arrêter
      }
      for (const [x, z] of SPAWNS) await ctx.placeAt(x + 0.5, Y, z + 0.5, `point retirer ${game} spawn`);
      await ctx.placeAt(500.5, Y, 480.5, `point retirer ${game} spectateur`);
      for (let i = 0; i < ROWS.length; i++) {
        const r = i + 1;
        await ctx.placeAt(500.5, Y, ROWS[i] + 0.5, `point retirer ${game} rangee${r}_debut`);
        await ctx.placeAt(514.5, Y, ROWS[i] + 0.5, `point retirer ${game} rangee${r}_fin`);
        await ctx.placeAt(507.5, Y, ROWS[i] + 1.5, `point retirer ${game} rangee${r}_place`);
      }
      for (const z of ROWS) await ctx.raw(`/fill 500 -61 ${z} 514 -61 ${z} minecraft:grass_block`, 150);
    }
    const lines = (await ctx.cmd(`point liste ${game}`)).join(' | ');
    assert.match(lines, /Spawn joueur \(attente\) 0\/15/, lines);
  },
};
