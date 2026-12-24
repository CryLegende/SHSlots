<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHSlots

*Emplacements d'affichage temporaires (pseudo et message) attribués aux joueurs, avec placeholders et modération.*

<img src="https://img.shields.io/badge/Paper-26.4-f2a900?style=for-the-badge" alt="Paper 26.4"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale-3aa655?style=for-the-badge" alt="SkyHand Opale">

</div>

---

## Présentation

Emplacements d'affichage temporaires (pseudo et message) attribués aux joueurs, avec placeholders et modération.

Utilisé sur : **Opale**.

Les données sont tenues par le serveur : `slots_data.json`, `users.yml` et la liste `blacklist` de `config.yml`. La blacklist est la seule partie de `config.yml` que le plugin change, sans toucher au reste du fichier. Tant qu'un slot est pris, son temps restant est écrit chaque minute.

## Annonce et visites

`/slotmessage [annonce]` écrit l'annonce de son slot : sans texte, une fenêtre avec aperçu (chat sur un client d'avant 1.21.6). `/slotvisite <pseudo>` compte la visite (une fois par joueur, ni le sponsor ni son île, `clics.placeholder-ile`) puis lance `clics.commande`. À la fin du slot, le sponsor lit ce nombre avec un bouton pour réserver à nouveau ; absent, il le lit à sa connexion.

## Dépendances

- Obligatoires : `PlaceholderAPI`
- Optionnelles : `Vault` (prix en argent de `/shslots rent`), `LiteBans` (un joueur muet n'écrit pas d'annonce), `ViaVersion` (version du client, pour la fenêtre), `SHLogs`, `SHSkins` (têtes des menus d'administration avec le skin du joueur ; sans lui, têtes sans texture : Steve ou Alex)

## Commandes

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/slotmessage [annonce]` | — | Écrit ou change l'annonce de son slot. | — |
| `/slotvisite <pseudo>` | — | Va sur l'île d'un sponsor en comptant la visite. | — |
| `/shslots set <slot> <joueur> <temps>` | — | Attribue un slot à un joueur pour une durée (exemple : `1h30m`). S'il l'a déjà, son annonce reste. | `shslots.admin.set` |
| `/shslots rent <slot> <joueur> <temps>` | — | Le joueur réserve un slot libre et le paie (section `rental` de `config.yml`). | `shslots.admin.rent` |
| `/shslots remove <joueur>` | — | Retire le slot d'un joueur. | `shslots.admin.remove` |
| `/shslots blacklist <add\|remove> <joueur>` | — | Ajoute un joueur à la blacklist des slots, ou l'en retire. | `shslots.admin.blacklist` |
| `/shslots blacklist list` | — | Liste les joueurs blacklistés avec la date de leur sanction. | `shslots.admin.blacklist` |
| `/shslots menu` | `/shslots admin` | Ouvre le menu d'administration (joueur seulement). | `shslots.admin.menu` |
| `/shslots list` | — | Liste les slots occupés avec leur joueur, leur temps restant et leur message. | `shslots.admin.list` |
| `/shslots reload` | — | Recharge `config.yml` et `messages.yml` ; si un fichier est illisible, l'ancienne configuration reste active. Ne touche ni aux slots, ni à `users.yml`. | `shslots.admin.reload` |

Toutes les sous-commandes marchent depuis la console, sauf `menu`. Les boutons du menu d'administration testent aussi les permissions : libérer un slot demande `shslots.admin.remove`, la blacklist demande `shslots.admin.blacklist`.

`/shslots rent` est la commande du menu de réservation : `[console] shslots rent 1 %player_name% 5h`. Elle vérifie la blacklist, que le slot est libre, que le joueur n'en a pas déjà un, puis qu'il a l'argent (par Vault) et l'objet demandés, et prend le tout avant de donner le slot. Un refus est expliqué au joueur (`rent…` de `messages.yml`) et rien n'est pris. Chaque réservation est écrite dans le fichier `reservations` de SHLogs.

Un joueur dont le slot expire n'attend plus de message : il peut en réserver un autre tout de suite.

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shslots.admin` | Toutes les sous-commandes de `/shslots`. | `op` |
| `shslots.admin.set` | `/shslots set`, attribue un slot à un joueur. | `op` |
| `shslots.admin.rent` | `/shslots rent`, fait payer à un joueur le slot qu'il réserve. | `op` |
| `shslots.admin.remove` | `/shslots remove`, retire le slot d'un joueur. | `op` |
| `shslots.admin.blacklist` | `/shslots blacklist`, gère et liste la blacklist des slots. | `op` |
| `shslots.admin.menu` | `/shslots menu`, ouvre le menu d'administration. | `op` |
| `shslots.admin.list` | `/shslots list`, liste les slots occupés. | `op` |
| `shslots.admin.reload` | `/shslots reload`, recharge `config.yml` et `messages.yml`. | `op` |

## Placeholders

Fournis par PlaceholderAPI, identifiant `shslots`. `<n>` est le numéro du slot (1 à `max_slots`) ; un slot libre ou expiré répond `none`.

| Placeholder | Valeur |
|---|---|
| `%shslots_<n>_player%` | Pseudo du titulaire. |
| `%shslots_<n>_message1%` à `%shslots_<n>_message3%` | Les trois lignes du message. |
| `%shslots_<n>_time%` | Temps restant en secondes. |
| `%shslots_<n>_timeformatted%` | Temps restant au format `hh:mm:ss`. |
| `%shslots_blacklisted%` | `true` si le joueur qui demande est dans la blacklist, sinon `false` (à mettre en condition de clic du menu de réservation, avant le paiement). |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHSlots/
├── <a href="src/main/resources/config.yml">config.yml</a>
└── <a href="src/main/resources/messages.yml">messages.yml</a>
</pre>

`config.yml` règle le nombre de slots, leur prix (`rental`), l'annonce (intervalle, son, commande du clic) ; `messages.yml` contient tous les textes (commande, menus d'administration, texte et survol de l'annonce).

Chaque message saisi par un joueur pour son slot est écrit dans le fichier `messages` du dossier `SHSlots` de SHLogs (`plugins/SHLogs/`). Sans SHLogs, les lignes passent dans la console. Le dernier message de chaque joueur, affiché dans le menu d'administration, reste dans `users.yml`.

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le pom parent et les classes communes viennent de [SHSocle](https://github.com/CryLegende/SHSocle) : `mvn install` dans son dossier avant la première compilation.

Le jar est généré dans `target/`.

SHSkins doit être installé dans le dépôt Maven local avant la compilation : `mvn install` dans `SHSkins-Velocity`.

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
