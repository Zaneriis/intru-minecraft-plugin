'use strict';
// Chrono caché : on pose l'arène (une cage (un spawn), 15 pupitres, 15 leviers posés sur de vrais blocs levier, le panneau d'affichage, un spectateur),
// puis on lance l'épreuve avec Bob intrus. Vérifie : arène complète, objectif annoncé en titre, 3, 2, 1, « Go ! », chrono dans la barre
// d'action puis caché (« ??? ») après 5 s, panneau d'affichage présent, pouvoir de l'intrus annoncé à lui seul, manche close faute d'appui
// (« Trop tard ! »), puis tout remis à neuf. Le clic droit sur l'objet d'arrêt n'est pas joué : Mineflayer n'a jamais réussi à déclencher
// une interaction de bloc sur ce serveur (voir le scénario 23). L'appui et le classement sont couverts par ChronoGameTest.
// Les bots n'envoient aucun mouvement : ils sont placés par la partie (téléportation sur les spawns).
const assert = require('node:assert/strict');
const { sleep } = require('../lib/client');

const Y = -60; // les pieds ; le sol est au bloc y = -61
const PANEL = [507.5, Y, 510.5];

module.exports = {
  name: 'Chrono caché : arène cage, 15 pupitres et leviers, objectif, 3-2-1, chrono caché à 5 s, pouvoir de l\'intrus, tout remis à neuf',
  timeout: 300000,
  async run(ctx) {
    const game = 'chrono';
    const placed = [];
    try {
      // 1. Le décor : une cage et 15 pupitres côte à côte (pupitre + levier, deux blocs d'écart), le panneau, un spectateur.
      for (let i = 0; i < 15; i++) {
        const x = 500 + 2 * i;
        await ctx.raw(`/setblock ${x} -60 503 minecraft:lever[face=floor]`, 60);
        placed.push(x);
        await ctx.placeAt(x + 0.5, Y, 500.5, `point poser ${game} pupitre`);
      }
      await ctx.placeAt(500.5, Y, 520.5, `point poser ${game} spawn`);
      for (let i = 0; i < 14; i++) await ctx.placeAt(500.5 + 2 * i, Y + 1, 503.5, `point poser ${game} levier`);
      let lines = (await ctx.cmd('verifier')).join(' | ');
      assert.match(lines, /✘ Chrono caché/, `14 leviers sur 15 : incomplet. ${lines}`);
      await ctx.placeAt(528.5, Y + 1, 503.5, `point poser ${game} levier`);
      await ctx.placeAt(...PANEL, `point poser ${game} objectif`);
      await ctx.placeAt(PANEL[0] + 4, PANEL[1], PANEL[2], `point poser ${game} temps`);
      await ctx.placeAt(PANEL[0] + 8, PANEL[1], PANEL[2], `point poser ${game} temps2`);
      await ctx.placeAt(500.5, Y, 515.5, `point poser ${game} spectateur`);
      lines = (await ctx.cmd('verifier')).join(' | ');
      assert.match(lines, /✔ Chrono caché/, lines);

      // 2. Lancement : Bob est l'intrus. Conseil, roue et règles passés, l'épreuve démarre.
      const answer = (await ctx.cmd(`tester ${game} intrus Bob`, 500)).join(' | ');
      assert.match(answer, /Intrus imposé : Bob/, answer);
      await ctx.waitPhase('COUNCIL');
      await ctx.cmd('skip', 300);
      await ctx.cmd('skip', 300);
      await ctx.waitPhase('BRIEFING', 10000);
      const bob = ctx.players.Bob;
      await bob.waitFor('actionbar', (e) => /Ton pouvoir : tu entends un tic-tac à chaque seconde/.test(e.text), { timeout: 20000, label: "pouvoir de l'intrus" });
      await ctx.cmd('skip', 300);
      await ctx.waitPhase('RUNNING', 10000);

      // 3. L'objectif est annoncé en titre, puis 3, 2, 1 et « Go ! », pour tout le monde.
      for (const c of ctx.everyone) {
        await c.waitFor('title', (e) => /^\d\d,\d0 s$/.test(e.text), { timeout: 20000, label: `objectif pour ${c.name}` });
        await c.waitFor('title', (e) => e.text === 'Go !', { timeout: 20000, label: `Go pour ${c.name}` });
      }
      // Le pouvoir n'est annoncé qu'à l'intrus.
      for (const c of ctx.everyone) {
        if (c.name !== 'Bob') assert.ok(!c.find('actionbar', (e) => /tic-tac/.test(e.text)), `${c.name} n'a pas le pouvoir de l'intrus`);
      }

      // 4. Le chrono défile dans la barre d'action (au centième), puis il est caché : « ??? » après 5 s.
      const alice = ctx.players.Alice;
      await alice.waitFor('actionbar', (e) => /^\d+,\d\d s$/.test(e.text), { timeout: 5000, label: 'chrono visible' });
      await alice.waitFor('actionbar', (e) => e.text === '???', { timeout: 10000, label: 'chrono caché à 5 s' });
      assert.ok(!alice.find('actionbar', (e) => /^([6-9]|\d\d),\d\d s$/.test(e.text)), 'aucun temps affiché au-delà de 5 s');

      // 5. Le panneau d'affichage flotte à l'endroit posé.
      const panel = (await ctx.raw(`/execute if entity @e[type=minecraft:text_display,x=${PANEL[0]},y=${PANEL[1] + 1.6},z=${PANEL[2]},distance=..2] run tellraw Admin {"text":"PANEL_HERE"}`, 600)).some((t) => t.includes('PANEL_HERE'));
      assert.ok(panel, "le panneau d'affichage est présent");

      // 6. Personne n'appuie : la manche s'arrête d'elle-même (objectif + 10 s), « Trop tard ! » pour tous.
      for (const c of ctx.everyone) await c.waitFor('title', (e) => e.text === 'Trop tard !', { timeout: 45000, label: `manche close pour ${c.name}` });
      assert.ok(!ctx.admin.find('chat', (e) => /Exception|erreur interne/i.test(e.text)), 'aucune erreur dans le chat pendant l\'épreuve');

      // 7. On termine l'épreuve : retour au conseil, panneau retiré.
      await ctx.cmd('skip', 500);
      await ctx.waitPhase('VOTE', 15000);
      await sleep(500);
      const left = (await ctx.raw(`/execute if entity @e[type=minecraft:text_display,x=${PANEL[0]},y=${PANEL[1] + 1.6},z=${PANEL[2]},distance=..2] run tellraw Admin {"text":"PANEL_LEFT"}`, 600)).some((t) => t.includes('PANEL_LEFT'));
      assert.ok(!left, "le panneau est retiré à la fin de l'épreuve");
      await ctx.cmd('stop', 500);
    } finally {
      // 8. Pas de trace : points retirés, blocs retirés.
      await ctx.cmd('stop', 300).catch(() => {});
      for (let i = 0; i < 15; i++) {
        const x = 500 + 2 * i;
        await ctx.placeAt(x + 0.5, Y, 500.5, `point retirer ${game} pupitre`).catch(() => {});
        await ctx.placeAt(x + 0.5, Y + 1, 503.5, `point retirer ${game} levier`).catch(() => {});
      }
      await ctx.placeAt(500.5, Y, 520.5, `point retirer ${game} spawn`).catch(() => {});
      await ctx.placeAt(...PANEL, `point retirer ${game} objectif`).catch(() => {});
      await ctx.placeAt(PANEL[0] + 4, PANEL[1], PANEL[2], `point retirer ${game} temps`).catch(() => {});
      await ctx.placeAt(PANEL[0] + 8, PANEL[1], PANEL[2], `point retirer ${game} temps2`).catch(() => {});
      await ctx.placeAt(500.5, Y, 515.5, `point retirer ${game} spectateur`).catch(() => {});
      await ctx.raw('/fill 500 -60 503 530 -60 503 minecraft:air', 150).catch(() => {});
    }
    const lines = (await ctx.cmd(`point liste ${game}`)).join(' | ');
    assert.match(lines, /Pupitre : où se tient le mannequin \(regard vers le levier\) 0\/15/, lines);
  },
};
