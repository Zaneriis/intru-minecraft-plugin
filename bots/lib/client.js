'use strict';
// Un bot Mineflayer qui note tout ce que le serveur lui envoie (titres, boss bars, chat, sons…),
// pour que les scénarios puissent vérifier ce qu'un vrai joueur recevrait.
const mineflayer = require('mineflayer');
const nbt = require('prismarine-nbt');

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

/** Texte brut d'un composant de chat, quel que soit son format (chaîne JSON, objet, NBT). */
function plain(c) {
  if (c === null || c === undefined) return '';
  if (typeof c === 'string') {
    if (c.startsWith('{') || c.startsWith('[') || c.startsWith('"')) {
      try {
        return plain(JSON.parse(c));
      } catch {
        return c;
      }
    }
    return c;
  }
  if (typeof c === 'number' || typeof c === 'boolean') return String(c);
  if (Array.isArray(c)) return c.map(plain).join('');
  if (typeof c === 'object') {
    if (typeof c.type === 'string' && c.value !== undefined && !('text' in c)) {
      try {
        return plain(nbt.simplify(c));
      } catch {
        return '';
      }
    }
    return plain(c.text) + plain(c.translate) + plain(c.with) + plain(c.extra);
  }
  return '';
}

const MODES = ['survival', 'creative', 'adventure', 'spectator'];

const jsonSafe = (_, v) => (typeof v === 'bigint' ? v.toString() : v);

class Client {
  constructor(name, bot) {
    this.name = name;
    this.bot = bot;
    this.log = [];
    this.mode = undefined;
    this.teamMembers = new Map();
    this.attach();
  }

  static connect(name, { host = '127.0.0.1', port = 25565, version = '26.1', timeout = 90000 } = {}) {
    return new Promise((resolve, reject) => {
      // Pas de physique : les bots restent où ils apparaissent. (Les paquets de mouvement traduits par Via vers 26.3
      // étaient refusés par le serveur : « Invalid move player packet received ».)
      const bot = mineflayer.createBot({
        host,
        port,
        username: name,
        version,
        auth: 'offline',
        hideErrors: false,
        physicsEnabled: false,
      });
      const client = new Client(name, bot);
      const timer = setTimeout(() => reject(new Error(`${name} : pas de spawn en ${timeout} ms`)), timeout);
      bot.once('spawn', () => {
        clearTimeout(timer);
        resolve(client);
      });
      bot.once('kicked', (reason) => {
        clearTimeout(timer);
        reject(new Error(`${name} expulsé à la connexion : ${plain(reason)}`));
      });
      bot.once('error', (err) => {
        clearTimeout(timer);
        reject(new Error(`${name} erreur : ${err.message}`));
      });
    });
  }

  push(kind, data = {}) {
    this.log.push({ i: this.log.length, t: Date.now(), kind, ...data });
  }

  attach() {
    const c = this.bot._client;
    // Les bots restent immobiles : on n'envoie aucun paquet de mouvement. Ceux que Mineflayer fabrique pour
    // 26.1, traduits par Via vers 26.3, sont refusés par le serveur (« Invalid move player packet received »).
    const write = c.write.bind(c);
    c.write = (name, params) => {
      if (['position', 'position_look', 'look', 'flying'].includes(name)) return undefined;
      return write(name, params);
    };
    c.on('packet', (data, meta) => {
      switch (meta.name) {
        case 'set_title_text':
          this.push('title', { text: plain(data.text) });
          break;
        case 'set_title_subtitle':
          this.push('subtitle', { text: plain(data.text) });
          break;
        case 'clear_titles':
          this.push('title_clear');
          break;
        case 'boss_bar':
          if (data.action === 0) this.push('bossbar_add', { id: data.entityUUID, text: plain(data.title), health: data.health });
          else if (data.action === 1) this.push('bossbar_remove', { id: data.entityUUID });
          else if (data.action === 3) this.push('bossbar_title', { id: data.entityUUID, text: plain(data.title) });
          break;
        case 'game_state_change':
          if (data.reason === 3 || data.reason === 'change_game_mode') this.mode = MODES[Math.floor(data.gameMode)];
          break;
        case 'position':
          this.push('teleport', { x: data.x, y: data.y, z: data.z, id: data.teleportId });
          break;
        case 'action_bar':
          this.push('actionbar', { text: plain(data.text) });
          break;
        case 'teams': {
          this.push('team', { text: JSON.stringify(data, jsonSafe) });
          // Appartenance aux équipes, pour savoir qui porte une croix ou un check devant son pseudo.
          const name = data.team;
          const mode = data.mode;
          // Le mode est un nombre ou un nom selon la version du protocole : création, retrait, ajout, départ de joueurs.
          const players = data.players ?? [];
          if (mode === 0 || mode === 'add') this.teamMembers.set(name, new Set(players));
          else if (mode === 1 || mode === 'remove') this.teamMembers.delete(name);
          else if (mode === 3 || mode === 'join') {
            const set = this.teamMembers.get(name) ?? new Set();
            players.forEach((p) => set.add(p));
            this.teamMembers.set(name, set);
          } else if (mode === 4 || mode === 'leave') players.forEach((p) => this.teamMembers.get(name)?.delete(p));
          break;
        }
        case 'scoreboard_display_objective':
          this.push('score_display', { position: String(data.position), name: String(data.name ?? '') });
          break;
        case 'scoreboard_objective':
          // action 0 = créé, 1 = retiré (ce qui vide aussi l'emplacement où il était affiché), 2 = modifié.
          this.push('score_objective', { name: String(data.name ?? ''), action: String(data.action) });
          break;
        case 'scoreboard_score':
          this.push('score_value', { text: JSON.stringify(data, jsonSafe) });
          break;
        case 'system_chat':
          this.push('chat', { text: plain(data.content) });
          break;
        case 'player_chat':
          this.push('chat', { text: plain(data.unsignedContent || data.plainMessage || '') });
          break;
        default:
          if (meta.name.includes('sound')) {
            this.push('sound', { desc: JSON.stringify(data, jsonSafe) });
          } else if (/score|objective/.test(meta.name)) {
            // Noms de paquets de scoreboard variables selon la version : on les garde tous pour le diagnostic.
            this.push('score_raw', { text: `${meta.name} ${JSON.stringify(data, jsonSafe)}` });
          }
      }
    });
  }

  /** Repère dans le journal : « depuis maintenant ». */
  mark() {
    return this.log.length;
  }

  all(kind, since = 0) {
    return this.log.slice(since).filter((e) => e.kind === kind);
  }

  texts(kind, since = 0) {
    return this.all(kind, since).map((e) => e.text);
  }

  find(kind, pred = () => true, since = 0) {
    return this.log.slice(since).find((e) => e.kind === kind && pred(e));
  }

  /** Attend (journal déjà reçu compris, à partir de {@code since}) un événement qui satisfait {@code pred}. */
  async waitFor(kind, pred, { since = 0, timeout = 15000, label = kind } = {}) {
    const end = Date.now() + timeout;
    for (;;) {
      const found = this.find(kind, pred, since);
      if (found) return found;
      if (Date.now() > end) {
        throw new Error(`${this.name} : « ${label} » jamais reçu en ${timeout} ms.\n${this.dump(since)}`);
      }
      await sleep(50);
    }
  }

  async waitUntil(cond, { timeout = 15000, label = 'condition' } = {}) {
    const end = Date.now() + timeout;
    for (;;) {
      if (cond()) return;
      if (Date.now() > end) throw new Error(`${this.name} : « ${label} » jamais vraie en ${timeout} ms.`);
      await sleep(50);
    }
  }

  /** Dernier contenu utile du journal, pour les messages d'échec. */
  dump(since = 0, max = 25) {
    const lines = this.log
      .slice(since)
      .filter((e) => e.kind !== 'sound')
      .slice(-max)
      .map((e) => `   ${e.kind}: ${JSON.stringify(e.text ?? e.id ?? '')}`);
    return `  Derniers événements de ${this.name} :\n${lines.join('\n') || '   (aucun)'}`;
  }

  say(text) {
    this.bot.chat(text);
  }

  /** Le bot {@code name} tel que ce client le voit (entité), ou undefined s'il n'est pas à portée. */
  entityOf(name) {
    return this.bot.players[name]?.entity;
  }

  /** Nom de l'objet que {@code name} tient en main, vu par ce client (null si la main est vide). */
  seesHeldItem(name) {
    return this.entityOf(name)?.heldItem?.name ?? null;
  }

  /** Vrai si {@code name} brille (effet lumineux) du point de vue de ce client. */
  seesGlowing(name) {
    const flags = this.entityOf(name)?.metadata?.[0];
    return typeof flags === 'number' && (flags & 0x40) !== 0;
  }

  /** Nombre d'entités « texte flottant » visibles (croix et checks au-dessus des têtes). */
  marksVisible() {
    return Object.values(this.bot.entities).filter((e) => e.name === 'text_display').length;
  }

  /** Nombre de joueurs qui portent une croix ou un check devant leur pseudo (équipes « prêt » et vote). */
  nameMarks() {
    const all = new Set();
    for (const team of ['intrus_pret_oui', 'intrus_pret_non']) (this.teamMembers.get(team) ?? new Set()).forEach((p) => all.add(p));
    return all.size;
  }

  gameMode() {
    return this.mode ?? this.bot.game?.gameMode;
  }

  /** Nom de l'objet dans un emplacement de la barre rapide (0 à 8), ou null. */
  hotbar(slot) {
    const item = this.bot.inventory.slots[36 + slot];
    return item ? item.name : null;
  }

  async quit() {
    try {
      this.bot.quit();
    } catch {
      /* déjà déconnecté */
    }
    await sleep(200);
  }
}

module.exports = { Client, plain, sleep };
