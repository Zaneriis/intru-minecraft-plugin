'use strict';
const { Client, sleep } = require('./client');

/** Ce que reçoit chaque scénario : les bots connectés et quelques raccourcis pour piloter la partie. */
class Context {
  constructor(admin, players) {
    this.admin = admin; // « Admin » : opérateur, lance les commandes ; il joue aussi
    this.players = players; // les autres bots, par nom
    this.everyone = [admin, ...Object.values(players)];
    this.aborted = false; // vrai quand un scénario a dépassé son délai : ses commandes ne doivent plus partir
  }

  abort() {
    this.aborted = true;
  }

  checkAlive() {
    if (this.aborted) throw new Error('Scénario abandonné (délai dépassé).');
  }

  /** Lance une commande /intrus en tant qu'admin et rend les lignes de chat reçues en réponse. */
  async cmd(args, waitMs = 600) {
    this.checkAlive();
    const since = this.admin.mark();
    this.admin.say(`/intrus ${args}`);
    await sleep(waitMs);
    return this.admin.texts('chat', since);
  }

  /** Envoie une ligne de chat telle quelle (autre commande que /intrus) et rend les réponses reçues. */
  async raw(text, waitMs = 600) {
    this.checkAlive();
    const since = this.admin.mark();
    this.admin.say(text);
    await sleep(waitMs);
    return this.admin.texts('chat', since);
  }

  /** Texte de {@code /intrus status} (manche, étape, intrus) ou « Aucune partie en cours. ». */
  async status() {
    this.checkAlive();
    const since = this.admin.mark();
    this.admin.say('/intrus status');
    const line = await this.admin.waitFor('chat', (e) => /Manche|Aucune partie/.test(e.text), {
      since,
      timeout: 8000,
      label: '/intrus status',
    });
    return line.text;
  }

  async waitPhase(phase, timeout = 30000) {
    const end = Date.now() + timeout;
    let last = '';
    while (Date.now() < end) {
      last = await this.status();
      if (new RegExp(`étape ${phase}\\b`).test(last)) return last;
      await sleep(300);
    }
    throw new Error(`Étape ${phase} jamais atteinte en ${timeout} ms (dernier état : « ${last} »).`);
  }

  /** Attend que {@code /intrus status} réponde un texte qui satisfait {@code regex}. */
  async waitStatus(regex, timeout = 30000) {
    const end = Date.now() + timeout;
    let last = '';
    while (Date.now() < end) {
      last = await this.status();
      if (regex.test(last)) return last;
      await sleep(300);
    }
    throw new Error(`État ${regex} jamais atteint en ${timeout} ms (dernier état : « ${last} »).`);
  }

  async waitNoGame(timeout = 30000) {
    const end = Date.now() + timeout;
    while (Date.now() < end) {
      if (/Aucune partie/.test(await this.status())) return;
      await sleep(300);
    }
    throw new Error(`La partie ne s'est pas terminée en ${timeout} ms.`);
  }

  /** Remet le serveur dans l'état de départ : plus de partie, tout le monde joueur. */
  async reset() {
    await this.cmd('stop', 400);
    for (const name of Object.keys(this.players)) {
      await this.cmd(`joueur ${name}`, 150);
    }
    await sleep(500);
  }

  async waitUntilAny(cond, { timeout = 15000, label = 'condition' } = {}) {
    const end = Date.now() + timeout;
    while (!cond()) {
      if (Date.now() > end) throw new Error(`« ${label} » jamais vraie en ${timeout} ms.`);
      await sleep(50);
    }
  }

  byName(name) {
    const found = this.everyone.find((c) => c.name === name);
    if (!found) throw new Error(`Bot inconnu : ${name}`);
    return found;
  }

  /** Téléporte tout le monde sur Admin : les coups ne portent qu'à quelques blocs. */
  async gatherEveryone() {
    this.admin.say('/tp @a Admin');
    for (const c of this.everyone) {
      for (const other of this.everyone) {
        if (other !== c) await c.waitUntil(() => c.entityOf(other.name), { label: `${c.name} voit ${other.name}` });
      }
    }
  }

  /** Place Admin à (x, y, z) puis lance une commande /intrus (pour poser les points aux bons endroits). */
  async placeAt(x, y, z, args) {
    this.admin.say(`/tp Admin ${x} ${y} ${z}`);
    await sleep(120);
    return this.cmd(args, 120);
  }

  /** Déconnecte le bot {@code name} et rend après coup un nouveau client reconnecté (il remplace l'ancien dans le contexte). */
  async reconnect(name, { stayAway = 0 } = {}) {
    this.checkAlive();
    const old = this.byName(name);
    await old.quit();
    await sleep(stayAway);
    const fresh = await Client.connect(name, this.opts);
    if (this.players[name]) this.players[name] = fresh;
    this.everyone[this.everyone.indexOf(old)] = fresh;
    return fresh;
  }

  /** Les bots qui jouent (pas spectateurs). */
  active() {
    return this.everyone.filter((c) => c.gameMode() !== 'spectator');
  }
}

module.exports = { Context };
