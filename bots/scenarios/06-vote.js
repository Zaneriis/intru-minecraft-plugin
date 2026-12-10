'use strict';
// Le vote par coup (PR 5) : annonce, boss bar, barre d'action, coups sans dégâts, changement de vote,
// révélation (sous-titre, son, lueur rouge), transferts de points, abstention.
const assert = require('node:assert/strict');
const { sleep } = require('../lib/client');

module.exports = {
  name: 'Vote par coup : frapper accuse sans dégâts, révélation en rouge, points transférés',
  timeout: 120000,
  async run(ctx) {
    const from = new Map(ctx.everyone.map((c) => [c, c.mark()]));
    await ctx.cmd('start', 300);
    await ctx.waitPhase('COUNCIL');
    await ctx.cmd('skip', 400); // rôle puis roue
    await ctx.cmd('skip', 400); // arrivée sur l'épreuve
    await ctx.waitPhase('BRIEFING', 10000);
    await ctx.cmd('skip', 400); // l'épreuve démarre (elle dure 2 s)

    const status = await ctx.waitPhase('VOTE', 20000);
    const intrusName = /intrus : (\w+)/.exec(status)[1];
    const intrus = ctx.byName(intrusName);
    const [a, b, c] = ctx.everyone.filter((x) => x !== intrus);

    // 3 s après l'arrivée : l'annonce, la boss bar de 15 s et la croix au-dessus des têtes.
    for (const x of ctx.everyone) {
      await x.waitFor('chat', (e) => e.text.includes("Qui est l'intrus"), { since: from.get(x), label: 'annonce du vote' });
      await x.waitFor('bossbar_add', (e) => e.text.startsWith('Vote'), { since: from.get(x), label: 'boss bar du vote' });
      await x.waitFor('sound', (e) => e.desc.includes('dulia:vote.call'), { since: from.get(x), label: 'son d\'appel' });
      await x.waitFor('actionbar', (e) => e.text.includes('Frappe le joueur que tu accuses'), {
        since: from.get(x),
        label: 'barre d\'action « Frappe le joueur »',
      });
    }
    await ctx.gatherEveryone();
    await a.waitUntil(() => a.nameMarks() >= 4, { label: 'marques devant les 4 pseudos' });

    // Frappe {target} depuis {attacker} jusqu'à ce que la barre d'action confirme « Joueur accusé : target ».
    const hit = async (attacker, target) => {
      for (let attempt = 1; attempt <= 4; attempt++) {
        const mark = attacker.mark();
        attacker.bot.attack(attacker.entityOf(target.name));
        try {
          await attacker.waitFor('actionbar', (e) => e.text.includes(`Joueur accusé : ${target.name}`), {
            since: mark,
            timeout: 1500,
            label: `vote contre ${target.name} (essai ${attempt})`,
          });
          if (attempt > 1) console.log(`  (${attacker.name} → ${target.name} : vote pris au ${attempt}e essai)`);
          return;
        } catch (err) {
          if (attempt === 4) throw err;
        }
      }
    };

    // a se trompe puis corrige ; b accuse l'intrus ; c s'abstient ; l'intrus accuse a (sans effet).
    await hit(a, b);
    await hit(a, intrus);
    await hit(b, intrus);
    intrus.bot.attack(intrus.entityOf(a.name));
    await a.waitFor('sound', (e) => e.desc.includes('dulia:vote.cast'), { since: from.get(a), label: 'son de vote' });

    // Contour jaune d'accusation : chacun ne voit briller que le joueur qu'il accuse, personne d'autre.
    await a.waitUntil(() => a.seesGlowing(intrusName), { label: `${a.name} voit briller ${intrusName} qu'il accuse` });
    await b.waitUntil(() => b.seesGlowing(intrusName), { label: `${b.name} voit briller ${intrusName} qu'il accuse` });
    await intrus.waitUntil(() => intrus.seesGlowing(a.name), { label: `${intrusName} voit briller ${a.name}` });
    assert.ok(!a.seesGlowing(b.name), `${a.name} ne doit plus voir briller ${b.name} (vote changé)`);
    assert.ok(!c.seesGlowing(intrusName) && !c.seesGlowing(a.name) && !c.seesGlowing(b.name),
      `${c.name} n'a accusé personne et ne doit voir briller personne`);
    assert.ok(!b.seesGlowing(a.name), `${b.name} ne doit pas voir briller ${a.name} (accusé par un autre)`);

    // Frapper ne fait aucun dégât.
    await sleep(500);
    for (const x of ctx.everyone) {
      assert.ok((x.bot.health ?? 20) >= 20, `${x.name} a perdu de la vie (${x.bot.health}) en étant frappé`);
    }

    // Fin du vote : révélation avant les transferts, pour tout le monde.
    for (const x of ctx.everyone) {
      await x.waitFor('subtitle', (e) => e.text === `L'intrus était : ${intrusName}`, {
        since: from.get(x),
        label: 'sous-titre de révélation',
        timeout: 20000,
      });
      await x.waitFor('sound', (e) => e.desc.includes('dulia:reveal.sting'), { since: from.get(x), label: 'son de révélation' });
      await x.waitFor('team', (e) => e.text.includes('intrus_rouge') && e.text.includes(intrusName), {
        since: from.get(x),
        label: 'équipe rouge de l\'intrus',
      });
    }
    await a.waitUntil(() => a.seesGlowing(intrusName), { label: `${intrusName} brille vu par ${a.name}` });

    // Les points : l'intrus paie 20 à chaque bon voteur, l'abstentionniste perd 20, l'intrus n'est pas pénalisé pour son vote.
    const chat = async (x, text) =>
      x.waitFor('chat', (e) => e.text.includes(text), { since: from.get(x), label: text, timeout: 10000 });
    await chat(ctx.admin, `${intrusName} donne 20 points à ${a.name}`);
    await chat(ctx.admin, `${intrusName} donne 20 points à ${b.name}`);
    await chat(ctx.admin, `${c.name} perd 20 points (pas de vote)`);
    await chat(ctx.admin, 'Classement général');

    // Après le vote : plus de croix ni de boss bar ; la partie se termine et la lueur s'éteint.
    await ctx.waitNoGame(30000);
    await a.waitUntil(() => !a.seesGlowing(intrusName), { label: 'lueur retirée', timeout: 10000 });
    await a.waitUntil(() => a.nameMarks() === 0, { label: 'croix retirées' });
    for (const x of ctx.everyone) {
      const added = x.all('bossbar_add', from.get(x)).length;
      const removed = x.all('bossbar_remove', from.get(x)).length;
      assert.equal(removed, added, `${x.name} : boss bars ajoutées (${added}) et retirées (${removed})`);
    }
  },
};
