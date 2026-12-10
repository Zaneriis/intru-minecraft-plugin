'use strict';
// Kit de setup 2/2 : /intrus setup (kit dans la barre rapide, inventaire sauvegardé puis rendu, pose et retrait de
// points au clic, changement de type, état, marqueurs visibles de l'admin seul, barre d'action) et /intrus tester
// (épreuve seule, intrus imposé). Travaille sur test-c, déjà posée par le scénario 00, et la laisse comme avant.
const assert = require('node:assert/strict');
const fs = require('fs');
const path = require('path');
const { sleep } = require('../lib/client');
const { offlineUuid } = require('../lib/offline-uuid');

const Y = -60;
const savedInventory = (ctx) => path.join(ctx.serverDir, 'plugins', 'Intrus', 'inventaires-setup', `${offlineUuid('Admin')}.yml`);
const diamonds = (c) => c.bot.inventory.items().filter((i) => i.name === 'diamond').reduce((n, i) => n + i.count, 0);

/** Clic droit (use) ou clic gauche (swing) avec l'objet de la barre rapide {slot}. */
async function click(client, slot, { right }) {
  client.bot.setQuickBarSlot(slot);
  await sleep(150);
  if (right) client.bot.activateItem();
  else client.bot.swingArm('right');
}

module.exports = {
  name: 'Kit de setup : /intrus setup (kit, pose, retrait, types, marqueurs privés) et /intrus tester',
  timeout: 150000,
  async run(ctx) {
    const admin = ctx.admin;
    const alice = ctx.players.Alice;

    // Un non-admin n'a ni le setup ni le test.
    for (const cmd of ['setup test-c', 'tester test-c']) {
      const since = alice.mark();
      alice.say(`/intrus ${cmd}`);
      await alice.waitFor('chat', (e) => e.text.includes("Tu n'as pas la permission"), { since, label: `refus de /intrus ${cmd}` });
    }
    assert.equal(alice.hotbar(0), null, "le non-admin ne reçoit pas de kit");

    // Des diamants dans l'inventaire de l'admin : ils doivent disparaître pendant le setup, puis revenir.
    await ctx.raw('/give Admin diamond 3', 400);
    await admin.waitUntil(() => diamonds(admin) >= 3, { label: 'diamants reçus' });
    const before = diamonds(admin);

    // Épreuve inconnue refusée.
    assert.match((await ctx.cmd('setup nimporte-quoi')).join(' | '), /Épreuve inconnue/);
    assert.notEqual(admin.hotbar(0), 'totem_of_undying', 'pas de kit après un refus');

    // Tout le monde se retrouve sur les spawns de test-c : l'admin y voit les marqueurs, les autres rien.
    await ctx.raw(`/tp @a 201.5 ${Y} 201.5`, 800);
    const since = admin.mark();
    const entered = (await ctx.cmd('setup test-c', 900)).join(' | ');
    assert.match(entered, /Mode setup/, entered);

    // Le kit remplace la barre rapide, l'inventaire est sauvegardé sur disque.
    await admin.waitUntil(() => admin.hotbar(0) === 'totem_of_undying', { label: 'outil de pose' });
    assert.equal(admin.hotbar(1), 'paper');
    assert.equal(admin.hotbar(2), 'book');
    assert.equal(admin.hotbar(8), 'barrier');
    await admin.waitUntil(() => diamonds(admin) === 0, { label: 'inventaire rangé' });
    assert.ok(fs.existsSync(savedInventory(ctx)), "l'inventaire doit être sauvegardé sur disque");
    await admin.waitFor('actionbar', (e) => e.text.includes('Setup « test-c » · Spawn joueur : 4/15'), {
      since,
      label: 'barre d\'action de progression',
    });

    // Marqueurs : visibles de l'admin seul.
    await admin.waitUntil(() => admin.marksVisible() >= 4, { label: 'les 4 spawns affichés à l\'admin' });
    await sleep(1500);
    for (const c of ctx.everyone.filter((x) => x !== admin)) {
      assert.equal(c.marksVisible(), 0, `${c.name} ne doit voir aucun marqueur`);
    }

    // Le kit ne peut ni être jeté ni déplacé.
    await admin.bot.tossStack(admin.bot.inventory.slots[36]).catch(() => {});
    await admin.bot.moveSlotItem(36, 9).catch(() => {});
    await sleep(800);
    assert.equal(admin.hotbar(0), 'totem_of_undying', "l'outil ne doit pas pouvoir être jeté ni déplacé");
    assert.equal(admin.bot.inventory.slots[9], null, 'rien ne doit atterrir dans l\'inventaire');

    // Clic droit : un point posé à ma position ; clic gauche : le plus proche retiré.
    await ctx.raw(`/tp Admin 300.5 ${Y} 300.5`, 500);
    let mark = admin.mark();
    await click(admin, 0, { right: true });
    await admin.waitFor('chat', (e) => e.text.includes('Spawn joueur posé : 5/15'), { since: mark, label: 'pose au clic droit' });
    await admin.waitFor('actionbar', (e) => e.text.includes('Spawn joueur : 5/15'), { since: mark, label: 'progression 5/15' });
    mark = admin.mark();
    await click(admin, 0, { right: false });
    await admin.waitFor('chat', (e) => e.text.includes('Spawn joueur retiré : 4/15'), { since: mark, label: 'retrait au clic gauche' });

    // Type de point : suivant au clic droit, précédent au clic gauche (le point spectateur est déjà posé : refus).
    mark = admin.mark();
    await click(admin, 1, { right: true });
    await admin.waitFor('chat', (e) => e.text.includes('Type de point : Point spectateur'), { since: mark, label: 'type suivant' });
    await admin.waitFor('actionbar', (e) => e.text.includes('Point spectateur : 1/1'), { since: mark, label: 'barre d\'action du nouveau type' });
    mark = admin.mark();
    await click(admin, 0, { right: true });
    await admin.waitFor('chat', (e) => e.text.includes('déjà 1/1'), { since: mark, label: 'maximum respecté pour le spectateur' });
    mark = admin.mark();
    await click(admin, 1, { right: false });
    await admin.waitFor('chat', (e) => e.text.includes('Type de point : Spawn joueur'), { since: mark, label: 'type précédent' });

    // L'état de l'arène dit ce qui est posé.
    mark = admin.mark();
    await click(admin, 2, { right: true });
    const status = await admin.waitFor('chat', (e) => /test-c/.test(e.text) && /Spawn joueur 4\/15/.test(e.text), { since: mark, label: 'état de l\'arène' });
    assert.match(status.text, /Spawn joueur 4\/15/, status.text);
    assert.match(status.text, /Point spectateur ✓/, status.text);

    // L'objet « quitter » rend l'inventaire.
    mark = admin.mark();
    await click(admin, 8, { right: true });
    await admin.waitFor('chat', (e) => e.text.includes('Mode setup quitté'), { since: mark, label: 'sortie par l\'objet' });
    await admin.waitUntil(() => diamonds(admin) === before, { label: 'diamants rendus' });
    assert.notEqual(admin.hotbar(0), 'totem_of_undying', 'le kit doit avoir disparu');
    assert.ok(!fs.existsSync(savedInventory(ctx)), 'la sauvegarde doit être supprimée une fois rendue');
    await admin.waitUntil(() => admin.marksVisible() === 0, { label: 'marqueurs retirés' });

    // Même chose par la commande, et sortir sans être en setup est refusé.
    assert.match((await ctx.cmd('setup test-c', 700)).join(' | '), /Mode setup/);
    await admin.waitUntil(() => admin.hotbar(0) === 'totem_of_undying', { label: 'kit de nouveau là' });
    assert.match((await ctx.cmd('setup quitter', 700)).join(' | '), /Mode setup quitté/);
    await admin.waitUntil(() => diamonds(admin) === before, { label: 'diamants rendus (commande)' });
    assert.match((await ctx.cmd('setup quitter', 300)).join(' | '), /pas en mode setup/);
    const lines = (await ctx.cmd('point liste test-c')).join(' | ');
    assert.match(lines, /Spawn joueur 4\/15/, `l'arène est laissée comme avant : ${lines}`);

    // /intrus tester : épreuve seule avec l'intrus imposé ; refus clairs.
    assert.match((await ctx.cmd('tester nimporte-quoi')).join(' | '), /Épreuve inconnue/);
    assert.match((await ctx.cmd('tester test-c intrus Inconnu')).join(' | '), /introuvable/);
    const launched = (await ctx.cmd('tester test-c intrus Bob', 700)).join(' | ');
    assert.match(launched, /Intrus imposé : Bob/, launched);
    assert.match(await ctx.status(), /intrus : Bob/);
    const roleFrom = new Map(ctx.everyone.map((c) => [c, c.mark()]));
    await ctx.cmd('skip', 500); // le rôle est révélé
    const role = (c) => c.texts('chat', roleFrom.get(c)).filter((t) => t.includes("Tu es l'intrus !")).length;
    assert.equal(role(ctx.players.Bob), 1, 'Bob est bien l\'intrus imposé');
    for (const c of ctx.everyone.filter((x) => x !== ctx.players.Bob)) assert.equal(role(c), 0, `${c.name} ne doit pas être l'intrus`);
    await ctx.cmd('stop', 500);
  },
};
