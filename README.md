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

## Dépendance : ProtocolLib

Le plugin dépend de **ProtocolLib** (`plugins/ProtocolLib.jar` sur le serveur) : Le bon bloc l'utilise pour cacher aux autres
joueurs le bloc tenu en main. Il faut le build de développement
(<https://github.com/dmulloy2/ProtocolLib/releases/tag/dev-build>), les versions publiées ne suivent pas les dernières
versions de Minecraft. La CI et `run.bat` le téléchargent.

## Workflow

- Une étape = une petite pull request, qui indique les fiches du document qu'elle couvre et donne une
  checklist de test en jeu.
- La CI (GitHub Actions) compile, lance les tests JUnit/MockBukkit, puis démarre un vrai serveur Paper 26.3 pour
  vérifier que le plugin se charge sans erreur.
- Rien n'arrive sur `main` sans relecture et test en jeu.
