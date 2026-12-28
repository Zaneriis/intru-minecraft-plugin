'use strict';
// Le couloir des portes : on construit un couloir en l'air (y = -51, sols en pierre sur x 500-506), on pose trois rangées de trois portes,
// leurs trois sols, l'arrivée, 15 spawns et un spectateur, puis on lance l'épreuve avec Bob intrus. Vérifie : arène complète,
// panneaux « Rangée n/3 », contour de l'intrus, une porte franchie par chaque bot (une seule est bonne : les deux autres bots sont
// éliminés avec leur titre, leur événement, puis passent en spectateur), le sol de la première section qui s'effondre au bout de 20 s,
// une chute dans le vide, la fin de l'épreuve puis le sol remis à neuf.
// Les bots n'envoient aucun mouvement ni ne tombent seuls : ils sont placés par /tp.
const assert = require('node:assert/strict');

const Y = -50; // les pieds ; le sol du couloir est au bloc y = -51
const DOORS = (z) => [501.5, 503.5, 505.5].map((x) => [x, Y, z]);
const ROWS = [DOORS(508.5), DOORS(516.5), DOORS(524.5)];
const SECTIONS = [
  [[500.5, Y, 500.5], [506.5, Y, 507.5]],
  [[500.5, Y, 509.5], [506.5, Y, 515.5]],
  [[500.5, Y, 517.5], [506.5, Y, 523.5]],
];
const SPAWNS = [];
for (let i = 0; i < 15; i++) SPAWNS.push([500.5 + (i % 5), Y, 500.5 + Math.floor(i / 5)]);
// Le décor d'une rangée 4 non jouée (4 joueurs : 3 rangées) : un mur de pierre, vidé au lancement puis remis à la fin.
const DECOR = [[500.5, Y, 535.5], [506.5, Y + 4, 535.5]];
const ARRIVAL = [503.5, Y, 528.5];
const ARRIVAL_2 = [505.5, Y, 530.5];
const SPECTATOR = [520.5, Y, 500.5];

module.exports = {
  name: 'Le couloir des portes : arène, panneaux, portes, éliminations, effondrement, chute, tout remis à neuf',
  timeout: 300000,
  async run(ctx) {
    const game = 'couloir';
    const bots = ['Alice', 'Bob', 'Carol'].map((n) => ctx.players[n]);
    const bob = ctx.players.Bob;
    const isBlock = async (x, y, z, block) =>
      (await ctx.raw(`/execute if block ${x} ${y} ${z} minecraft:${block} run tellraw Admin {\"text\":\"BLOCK_${x}_${z}_${block}\"}`, 450)).some((t) => t.includes(`BLOCK_${x}_${z}_${block}`));
    const exists = async (selector, word) =>
      (await ctx.raw(`/execute if entity ${selector} run tellraw Admin {\"text\":\"${word}\"}`, 450)).some((t) => t.includes(word));
    try {
      // 1. Le décor : un long couloir de pierre en l'air, puis les points.
      await ctx.raw('/fill 500 -51 500 506 -51 530 minecraft:stone', 800);
      await ctx.raw('/fill 500 -51 535 506 -47 535 minecraft:stone', 800);
      assert.ok(await isBlock(503, -48, 535, 'stone'), 'le mur du décor est construit');
      for (const [x, y, z] of DECOR) await ctx.placeAt(x, y, z, `point poser ${game} decor4_coin`);
      for (const [x, y, z] of SPAWNS) await ctx.placeAt(x, y, z, `point poser ${game} spawn`);
      await ctx.placeAt(...SPECTATOR, `point poser ${game} spectateur`);
      let lines = (await ctx.cmd('verifier')).join(' | ');
      assert.match(lines, /✘ Le couloir des portes/, lines);
      for (let r = 0; r < 3; r++) {
        // Chaque porte : deux coins (un en bas, l'autre trois blocs plus haut).
        for (const [d, [x, y, z]] of ROWS[r].entries()) {
          await ctx.placeAt(x, y, z, `point poser ${game} porte${r + 1}_${d + 1}_coin`);
          await ctx.placeAt(x, y + 2, z, `point poser ${game} porte${r + 1}_${d + 1}_coin`);
        }
        for (const [x, y, z] of SECTIONS[r]) await ctx.placeAt(x, y, z, `point poser ${game} section${r + 1}_coin`);
      }
      lines = (await ctx.cmd('verifier')).join(' | ');
      assert.match(lines, /✘ Le couloir des portes/, `sans arrivée l'arène est incomplète. ${lines}`);
      await ctx.placeAt(...ARRIVAL, `point poser ${game} arrivee`);
      lines = (await ctx.cmd('verifier')).join(' | ');
      assert.match(lines, /✘ Le couloir des portes/, `un seul coin d'arrivée : incomplet. ${lines}`);
      await ctx.placeAt(...ARRIVAL_2, `point poser ${game} arrivee`);
      lines = (await ctx.cmd('verifier')).join(' | ');
      assert.match(lines, /✔ Le couloir des portes/, lines);

      // 2. Lancement : Bob est l'intrus. Conseil, roue et règles passés, l'épreuve démarre.
      const answer = (await ctx.cmd(`tester ${game} intrus Bob`, 500)).join(' | ');
      assert.match(answer, /Intrus imposé : Bob/, answer);
      await ctx.waitPhase('COUNCIL');
      await ctx.cmd('skip', 300);
      await ctx.cmd('skip', 300);
      await ctx.waitPhase('BRIEFING', 10000);
      const startMark = new Map(ctx.everyone.map((c) => [c, c.mark()]));
      await ctx.cmd('skip', 300);
      await ctx.waitPhase('RUNNING', 10000);

      // 3. Départ : titre pour tous, boss bar d'effondrement, pouvoir de l'intrus annoncé à lui seul, barre d'action.
      for (const c of ctx.everyone) await c.waitFor('title', (e) => e.text === 'Choisis ta porte', { since: startMark.get(c), timeout: 30000, label: `départ pour ${c.name}` });
      assert.ok(await isBlock(503, -51, 503, 'stone'), 'la plateforme de départ est encore là au départ');
      assert.ok(await isBlock(503, -48, 535, 'air'), 'le décor de la rangée 4, non jouée, est retiré au lancement');
      await ctx.admin.waitFor('bossbar_add', (e) => /Le sol s'effondre dans 20 s/.test(e.text), { since: startMark.get(ctx.admin), timeout: 15000, label: 'boss bar' });
      await bob.waitFor('actionbar', (e) => /Ton pouvoir : à chaque rangée, une porte s'éclaire/.test(e.text), { timeout: 10000, label: "pouvoir de l'intrus" });
      await ctx.admin.waitFor('actionbar', (e) => /Rangée 1\/3/.test(e.text), { timeout: 10000, label: 'barre d\'action de la rangée' });

      // 4. Les panneaux « Rangée n/3 » au-dessus de chaque rangée ; le contour de l'intrus sur la première rangée.
      for (const z of [508.5, 516.5, 524.5]) {
        assert.ok(await exists(`@e[type=minecraft:text_display,x=503.5,y=-47,z=${z},distance=..2]`, `BOARD_${z}`), `panneau au-dessus de la rangée en z=${z}`);
      }
      assert.ok(await exists('@e[type=minecraft:block_display,x=503.5,y=-50,z=508.5,distance=..4]', 'OUTLINE'), 'contour lumineux de l\'intrus sur la première rangée');

      // 5. Chaque bot franchit une porte différente de la première rangée : une seule est bonne.
      const mark = new Map(bots.map((c) => [c, c.mark()]));
      for (let i = 0; i < 3; i++) await ctx.raw(`/tp ${bots[i].name} ${ROWS[0][i][0]} ${Y} ${ROWS[0][i][2]}`, 150);
      let eliminated = [];
      for (let t = 0; t < 40 && eliminated.length < 2; t++) {
        await new Promise((resolve) => setTimeout(resolve, 250));
        eliminated = bots.filter((c) => c.all('title', mark.get(c)).some((e) => e.text === 'Éliminé'));
      }
      assert.equal(eliminated.length, 2, `deux bots éliminés sur trois portes (une seule est bonne) : ${eliminated.map((c) => c.name)}`);
      const survivor = bots.find((c) => !eliminated.includes(c));
      for (const c of eliminated) {
        const sub = c.all('subtitle', mark.get(c)).map((e) => e.text).join('|');
        assert.match(sub, /Catapulté par un piston|Envoyé valser par un golem|Foudroyé|Tombé dans une trappe|Aplati par une enclume|Envoyé en orbite|Croqué|Transformé en poulet|Pulvérisé/, `sous-titre de l'événement pour ${c.name} : ${sub}`);
        await c.waitUntil(() => c.gameMode() === 'spectator', { label: `${c.name} passe en spectateur après l'événement`, timeout: 15000 });
      }
      const chat = ctx.admin.texts('chat', startMark.get(ctx.admin)).join(' | ');
      assert.equal((chat.match(/a pris la mauvaise porte \(rangée 1\)/g) || []).length, 2, `deux annonces au chat : ${chat}`);
      assert.notEqual(survivor.gameMode(), 'spectator', `${survivor.name} a franchi la bonne porte et reste en jeu`);

      // 6. Au bout de 20 s la plateforme de départ s'effondre ; les sections suivantes sont encore là.
      let gone = false;
      for (let i = 0; i < 60 && !gone; i++) gone = await isBlock(503, -51, 503, 'air');
      assert.ok(gone, 'la plateforme de départ a disparu au bout de 20 s');
      assert.ok(await isBlock(503, -51, 512, 'stone'), 'la section suivante est encore là');

      // 7. Une chute dans le vide élimine : l'admin (qui joue) puis le survivant tombent, l'épreuve se termine.
      const fallMark = ctx.admin.mark();
      await ctx.raw(`/tp Admin 503.5 -75 503.5`, 300);
      await ctx.raw(`/tp ${survivor.name} 503.5 -75 503.5`, 300);
      await ctx.admin.waitFor('chat', (e) => /est tombé dans le vide/.test(e.text), { since: fallMark, timeout: 15000, label: 'annonce de la chute' });
      await ctx.admin.waitFor('title', (e) => e.text === 'Personne n\'est arrivé', { since: fallMark, timeout: 25000, label: 'titre de fin' });

      // 8. Retour au conseil puis vote : le couloir est remis à neuf (la plateforme est revenue).
      await ctx.waitPhase('VOTE', 20000);
      assert.ok(await isBlock(503, -51, 503, 'stone'), 'la plateforme de départ est revenue à la fin');
      assert.ok(await isBlock(503, -48, 535, 'stone'), 'le décor de la rangée 4 est revenu à la fin');
      await ctx.cmd('stop', 500);
      assert.ok(!(await exists('@e[type=minecraft:text_display,x=503.5,y=-47,z=516.5,distance=..2]', 'BOARD_LEFT')), 'les panneaux sont retirés');
      assert.ok(!(await exists('@e[type=minecraft:block_display,x=503.5,y=-50,z=508.5,distance=..8]', 'OUTLINE_LEFT')), 'le contour est retiré');
    } finally {
      // 9. Pas de trace : points retirés, couloir effacé.
      await ctx.cmd('stop', 300).catch(() => {});
      await ctx.raw('/fill 500 -51 500 506 -51 530 minecraft:air', 800);
      await ctx.raw('/fill 500 -51 535 506 -47 535 minecraft:air', 800);
      for (const [x, y, z] of DECOR) await ctx.placeAt(x, y, z, `point retirer ${game} decor4_coin`);
      for (const [x, y, z] of SPAWNS) await ctx.placeAt(x, y, z, `point retirer ${game} spawn`);
      await ctx.placeAt(...SPECTATOR, `point retirer ${game} spectateur`);
      for (let r = 0; r < 3; r++) {
        // Chaque porte : deux coins (un en bas, l'autre trois blocs plus haut).
        for (const [d, [x, y, z]] of ROWS[r].entries()) {
          await ctx.placeAt(x, y, z, `point retirer ${game} porte${r + 1}_${d + 1}_coin`);
          await ctx.placeAt(x, y + 2, z, `point retirer ${game} porte${r + 1}_${d + 1}_coin`);
        }
        for (const [x, y, z] of SECTIONS[r]) await ctx.placeAt(x, y, z, `point retirer ${game} section${r + 1}_coin`);
      }
      await ctx.placeAt(...ARRIVAL, `point retirer ${game} arrivee`);
      await ctx.placeAt(...ARRIVAL_2, `point retirer ${game} arrivee`);
    }
    const lines = (await ctx.cmd(`point liste ${game}`)).join(' | ');
    assert.match(lines, /Spawn joueur \(plateforme de départ\) 0\/15/, lines);
  },
};
