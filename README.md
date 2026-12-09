# L'intrus — plugin Paper

Mode de jeu inspiré de « Spot the Sneak » (Wii Party) : une suite d'épreuves, un intrus secret à chaque manche
avec un pouvoir discret, et un vote après chaque épreuve pour le démasquer.

La spécification complète est le document de conception du projet.

## Version

- Minecraft **26.3**, Paper API `26.3.build.205-stable`
- Java **25**, Maven

## Développer

```bash
mvn verify                                  # compile, lance les tests, produit target/Intrus.jar
scripts/smoke-test.sh target/Intrus.jar     # démarre un vrai Paper 26.3 avec le plugin puis l'arrête
```

## Serveur de test local (Windows)

Double-clic sur `run.bat` (à la racine du dépôt). Le script :

1. met à jour le code (`git pull --ff-only` sur la branche courante) ;
2. trouve Java 25, ou télécharge Temurin 25 dans `run-local\outils` s'il n'est pas installé ;
3. compile le plugin avec le Maven Wrapper (`mvnw.cmd`, pas besoin d'installer Maven) ;
4. télécharge Paper (même version et build que `paper-api` dans `pom.xml`) ;
5. lance le serveur dans `run-local\serveur` avec le plugin. Connexion : **localhost**.

Dans la console : `op <pseudo>` pour se donner les droits, `stop` pour arrêter. Le monde, la config du plugin et
`server.properties` (mode hors ligne, écoute sur `127.0.0.1` seulement ; supprime `server-ip` pour jouer sur ton réseau) sont conservés d'un lancement à l'autre.

Options : `run.bat --no-pull`, `run.bat --tests` (lance aussi les tests), `run.bat --reset-config`
(régénère `plugins\Intrus\config.yml`). Copié seul dans un dossier vide, `run.bat` clone le dépôt à côté de lui
puis lance la version du dépôt. Il faut Git for Windows.

## Workflow

- Une étape = une petite pull request, qui indique les fiches du document qu'elle couvre et donne une
  checklist de test en jeu.
- La CI (GitHub Actions) compile, lance les tests JUnit/MockBukkit, puis démarre un vrai serveur Paper 26.3 pour
  vérifier que le plugin se charge sans erreur.
- Rien n'arrive sur `main` sans relecture et test en jeu.
