# MediSnap Vigilance — Prompt complémentaire n° 2

Ce document complète le fichier `MediSnap-Vigilance-Prompt.md`. Il doit être lu **après le premier prompt** et appliqué au même projet Android natif MediSnap. Il ne remplace ni les exigences de sécurité médicale, ni l'architecture et les fonctionnalités définies dans le premier document.

Développe réellement les fonctionnalités demandées en réutilisant le code existant. Si une fonctionnalité est déjà implémentée, vérifie-la et améliore-la uniquement si nécessaire, sans créer de doublon.

## 1. Contexte du projet et références

- Application : **MediSnap**, développée par DrComputer60290.
- Dépôt GitHub : https://github.com/DRCOMPUTER60290/medisnap
- Identifiant de l'application de production : `com.aistudio.medisnap.medapp`.
- Technologies : Android natif, Kotlin, Jetpack Compose, architecture et services déjà présents dans le dépôt.
- Vidéo à l'origine de la demande : https://youtube.com/shorts/iWvTgb3Sh8M
- Une version de test de Vigilance a déjà été réalisée et appréciée par le propriétaire. Examiner le dépôt et les branches disponibles, notamment `feature/medisnap-vigilance` si elle existe toujours, avant de réimplémenter des composants.
- L'application est déjà inscrite dans Google Play Console. La capture fournie par le propriétaire indique une version déployée en production à 100 % le 17 novembre 2026. Vérifier son état actuel dans la console avant de procéder.

La vidéo évoque 89 médicaments. Ce nombre sert de point de départ pour rechercher le bilan concerné, **pas de nombre immuable à coder en dur**.

## 2. Catalogue exhaustif des médicaments cités par Prescrire

Le premier prompt prévoit déjà un onglet « Médicaments à écarter ». Complète cette exigence afin que l'utilisateur dispose d'un **véritable catalogue consultable immédiatement**, et pas seulement d'un fil d'actualités ou d'une liste limitée à ses traitements.

### 2.1 Constituer et vérifier le catalogue

- Identifier le bilan officiel auquel la vidéo fait référence. Examiner la vidéo et sa transcription si elles sont accessibles, autrement s'appuyer sur le document officiel sans prétendre avoir consulté la vidéo.
- Rechercher la dernière édition réellement publiée par Prescrire, en distinguant édition historique et édition actuelle.
- Recenser toutes les entrées pertinentes, y compris les associations de substances et les cas limités à une forme, voie d'administration ou indication.
- Présenter séparément le nombre total de médicaments recensés dans le bilan et le nombre applicable au marché français, lorsqu'ils sont documentés.
- Ne pas confondre nombre de substances, entrées du bilan, spécialités commerciales et présentations CIP.
- Vérifier le nombre d'entrées uniques et justifier toute différence avec le nombre indiqué dans la vidéo.
- Associer les noms commerciaux français et génériques avec le référentiel officiel BDPM, sans extrapoler lorsqu'une correspondance ne peut pas être démontrée.
- Pour chaque entrée, conserver un identifiant stable, l'édition, la référence précise de la source, le périmètre, la date de vérification et le statut de validation.
- Respecter les droits de réutilisation : privilégier les données factuelles, les résumés originaux et les liens vers Prescrire ; ne pas recopier le texte intégral de ses publications.
- Ne pas créer de médicament fictif pour compléter le total. Signaler les données non vérifiées et ne pas les présenter comme validées.
- Fournir un rapport de couverture : nombre attendu, nombre extrait, nombre validé, nombre ambigu et motifs des écarts.

### 2.2 Catalogue disponible dès l'installation

- Inclure une base initiale validée ou un instantané public versionné dans les ressources de l'application lorsqu'il est possible de le redistribuer légalement.
- Rendre le catalogue utilisable hors connexion dès le premier lancement.
- Mettre ensuite à jour les données indépendamment d'une nouvelle publication sur le Play Store.
- Conserver la dernière version valide plutôt que remplacer le catalogue par une liste vide lors d'une erreur réseau.

## 3. Présentation visuelle de chaque médicament

L'utilisateur demande une liste lisible ressemblant à un catalogue de médicaments, avec une petite illustration à gauche et une icône d'alerte à droite de chaque ligne.

### 3.1 Composition d'une ligne

Afficher dans une liste Compose performante (par exemple avec LazyColumn) :

- **À gauche :** vignette de la spécialité identifiée si une image fiable et autorisée est disponible ; sinon pictogramme neutre de médicament.
- **Au centre :** nom principal (DCI ou nom officiel de l'entrée), noms commerciaux pertinents, forme ou voie concernée si nécessaire, source et année. Ajouter une explication courte du motif documenté lorsque l'espace le permet.
- **À droite :** icône de vigilance accompagnée d'un libellé explicite et accessible.
- **Sous la ligne ou dans la fiche détaillée :** lien vers la publication originale, statut de l'information, périmètre et date de vérification.

Exemple de structure (maquette textuelle, sans valeur médicale réelle) :

```text
┌──────────────────────────────────────────────────────────┐
│ [Vignette]  Nom de la substance             [!] Orange    │
│             Spécialités concernées                       │
│             Prescrire — édition vérifiée                  │
│             Consulter la fiche                           │
└──────────────────────────────────────────────────────────┘
```

La ligne entière doit être cliquable. Utiliser la charte graphique existante de MediSnap, le mode sombre, des zones tactiles confortables et des descriptions pour TalkBack. Ne pas transmettre une information uniquement par la couleur.

### 3.2 Gestion des illustrations

- Vérifier la provenance et les droits des images. Ne pas aspirer des photographies commerciales sans autorisation.
- Ne pas supposer que la BDPM expose des photographies de toutes les boîtes.
- N'afficher une photographie de boîte que lorsqu'elle correspond à la spécialité, au conditionnement et au dosage identifiés.
- Pour une entrée qui représente une substance et plusieurs spécialités, préférer une illustration générique non trompeuse.
- Ne pas générer par IA une fausse photographie de boîte susceptible d'être confondue avec un vrai médicament.
- Prévoir une icône neutre de remplacement dans tous les cas de chargement lent, d'image absente ou d'erreur.
- Mettre en cache les images autorisées, limiter leur taille et éviter tout chargement de photos personnelles dans le catalogue public.
- Ne jamais utiliser une image comme identifiant médical ni pour déduire une posologie.

## 4. Indicateurs de vigilance au bout de chaque ligne

Le propriétaire souhaite distinguer visuellement les médicaments pour lesquels l'attention est la plus urgente et ceux pour lesquels il existe une information importante.

Appliquer la classification du premier prompt sous la forme d'une **priorité d'information documentée**, et non d'un score universel de dangerosité ou d'une estimation du risque individuel.

| Niveau technique | Couleur | Libellé utilisateur | Condition de présentation |
|---|---|---|---|
| CRITICAL | Rouge | Alerte officielle prioritaire | Mesure urgente ou alerte officielle dont la priorité et le périmètre sont établis |
| WARNING | Orange | Vigilance importante | Information de sécurité importante ou avis indépendant défavorable, dont celui de Prescrire |
| AVAILABILITY | Jaune | Disponibilité | Rupture, tension ou information de disponibilité |
| INFORMATION | Bleu | Information | Information générale, documentaire ou scientifique validée |
| UNKNOWN (présentation distincte) | Gris | À vérifier | Correspondance ou information insuffisante ; ne signifie ni absence de risque ni alerte confirmée |

- La présence dans le bilan Prescrire ne rend pas automatiquement un médicament « rouge » ou interdit.
- Ne pas répartir les médicaments entre « dangereux » et « moyennement dangereux » sur la base de Gemini ou d'un nombre d'effets indésirables.
- Ne pas inventer de note sur 10, de pourcentage de risque, ni de hiérarchie des risques non établie.
- Afficher la provenance de la priorité, la catégorie, le statut réglementaire et l'étendue de l'alerte dans la fiche.
- Si plusieurs alertes sont applicables, présenter l'indicateur le plus prioritaire documenté et le nombre d'informations complémentaires. Ne pas mélanger priorité d'alerte et certitude de correspondance.
- Une correspondance incertaine doit porter la mention « À vérifier » même si l'alerte d'origine est rouge.
- Si l'utilisateur touche l'icône, expliquer pourquoi elle est affichée et ouvrir les détails pertinents.
- Aucun indicateur vert ne doit signifier « médicament sans danger ».

## 5. Croiser directement le catalogue avec les médicaments déjà possédés

Le premier prompt prévoit la surveillance des traitements (section 13) et une carte globale sur l'accueil (section 16). **Il faut en plus afficher ce résultat directement sur chaque médicament personnel**, sans obliger l'utilisateur à aller dans le centre Vigilance.

### 5.1 Écran d'accueil et liste des médicaments

- Intégrer le résultat de correspondance au composant existant de chaque carte ou ligne de médicament sur la page d'accueil.
- Réutiliser la même logique et les mêmes symboles que dans le catalogue public.
- Appliquer également ce comportement aux écrans de traitements, de stock, de profils familiaux et de détails d'un médicament lorsqu'ils existent.
- Ne pas modifier le nom, les horaires de prise, le dosage, le stock ou les rappels pour afficher l'information.
- Empêcher qu'une alerte masque les informations nécessaires à la prise prescrite.

Exemples de libellés selon les données effectivement validées :

- « Figure dans le bilan Prescrire [année] ».
- « Alerte officielle — consulter les détails ».
- « Correspondance possible — vérifier la forme ou le lot ».
- « Aucune alerte identifiée lors de la dernière vérification » ou absence de badge avec une indication de fraîcheur accessible.
- « Vérification indisponible — données du [date] » lorsque les données ne sont pas actualisées.

Une ligne personnelle peut afficher une petite icône avec un badge ou un encart discret. En cas d'alerte, toucher l'indicateur ouvre la fiche correspondante sans perdre le contexte de navigation.

### 5.2 Résumé des médicaments concernés

Compléter la carte globale Vigilance par :

- Nombre de médicaments personnels pour lesquels une correspondance est confirmée.
- Nombre de correspondances possibles à vérifier (séparé).
- Nombre d'alertes non consultées (séparé du nombre de médicaments).
- Accès direct à une vue filtrée « Mes médicaments concernés ».

Dans le catalogue public, ajouter un badge « Dans mes médicaments » pour les correspondances confirmées et une indication distincte pour les correspondances possibles.

### 5.3 Correspondances et actualisation

- Réutiliser le DrugMatchingEngine prévu au premier prompt.
- Comparer les médicaments déjà enregistrés dès l'activation du module, même sans les scanner de nouveau.
- Recalculer les correspondances après ajout, modification, suppression, changement de profil, migration ou mise à jour du catalogue.
- Traiter les génériques, spécialités de marque, associations et alias officiels.
- Respecter toutes les restrictions de voie, forme, dosage, indication, lot et autres conditions de la source.
- Si une donnée indispensable est inconnue, proposer une correction ou confirmation manuelle et ne pas affirmer que le traitement est affecté.
- Ne jamais envoyer la liste des médicaments personnels au moteur de veille centralisé.
- Isoler les résultats et les notifications entre profils.
- Éviter les notifications répétées pour une même correspondance et révision déjà notifiée.

## 6. Veille qui actualise réellement le catalogue

Le premier prompt définit déjà l'architecture cloud et les fréquences de collecte. Compléter ce système par une procédure dédiée aux éditions de Prescrire et à leur rapprochement avec les autres sources.

1. Détecter la publication d'une nouvelle édition ou la correction d'une édition existante sur les canaux autorisés.
2. Enregistrer le document, sa référence, sa date et son empreinte technique.
3. Extraire les entrées et les comparer à l'édition précédente : nouvelles entrées, entrées retirées, modifications de périmètre.
4. Mettre les entrées ambiguës ou nouvelles classifications médicales sensibles en file de validation.
5. Contrôler la cohérence du nombre d'entrées, des identifiants, des sources et des règles de correspondance.
6. Publier atomiquement un nouvel instantané versionné après les validations nécessaires.
7. Synchroniser cet instantané sur les appareils ; utiliser le signal générique FCM et WorkManager selon les contraintes du premier prompt.
8. Recalculer localement les résultats de l'ensemble des médicaments personnels et mettre à jour les icônes de l'accueil.
9. Notifier uniquement les nouvelles correspondances pertinentes ou modifications significatives.
10. Journaliser les échecs et conserver la dernière version validée avec son horodatage.

### Distinction importante entre les sources

- Une entrée Prescrire reste attribuée au bilan et à son édition.
- Une alerte officielle ANSM ou EMA peut compléter la fiche du même médicament, mais ne doit pas être présentée comme une entrée Prescrire si elle n'en est pas une.
- Conserver séparément les avis indépendants, les mesures officielles, les alertes de lots et les signaux en cours d'investigation.
- Une sortie du bilan ne prouve pas l'absence de risque. Conserver l'historique ainsi que le motif documenté si disponible.
- Une panne de collecte ne constitue pas un retrait d'alerte.
- Gérer les rectifications et annulations sans effacer l'historique de validation.
- Prévoir une procédure de retour à l'instantané validé précédent en cas d'erreur.

Les vérifications côté serveur doivent fonctionner même lorsque le téléphone est éteint. La réception et le recalcul local restent soumis à la connectivité et aux restrictions Android : ne pas promettre une fréquence ou une réception garantie sur le téléphone.

## 7. Recherche et expérience utilisateur

En complément des filtres du premier prompt :

- Permettre l'accès immédiat au catalogue complet même si aucun médicament n'a encore été enregistré.
- Proposer un filtre « Dans mes médicaments » et un filtre distinct « Correspondance à vérifier ».
- Proposer une recherche simple par DCI, nom commercial, alias officiel ou code du médicament, avec tolérance aux accents et à la casse.
- Distinguer recherche utilisateur dans le catalogue local et veille documentaire automatisée.
- Afficher les compteurs d'entrées réellement disponibles et les résultats des filtres.
- Gérer les états vides, chargement, erreur, données anciennes et résultats non confirmés.
- Ne pas imposer de connexion ou de nouveau scan pour consulter les données publiques si l'architecture le permet.
- Conserver les préférences et la navigation existantes.

## 8. Livrer un véritable APK installable pour validation

Le propriétaire veut pouvoir tester MediSnap directement sur son smartphone Android avant la publication définitive.

En complément du code source et des tests demandés au premier prompt :

- Préparer une variante de test distincte de la production, par exemple avec le suffixe d'application `.vigilance.test` si cette variante existe et fonctionne déjà.
- Vérifier que la variante de test n'écrase pas l'application de production et que ses données restent isolées.
- Expliquer que les médicaments de la version de production ne sont pas automatiquement transférés dans la version de test séparée.
- Utiliser des données de test isolées et, lorsque les services cloud sont activés, une configuration adaptée à l'environnement de test. Ne pas réutiliser par défaut les données sensibles ou les secrets de production.
- Compiler réellement un APK signé installable sur les appareils compatibles.
- Vérifier l'identifiant de package, la version, la signature, les permissions et l'intégrité de l'APK ainsi que l'ABI si nécessaire.
- Conserver une signature de test cohérente entre builds si des mises à jour successives de la version de test doivent être installées sans désinstallation.
- Publier l'APK comme artefact de CI ou autre téléchargement contrôlé, avec un nom clair, un checksum SHA-256, le commit associé et les instructions d'installation.
- Fournir un lien de téléchargement effectif du fichier, pas seulement des commandes de compilation ou une promesse.
- Préciser les limites des tests effectivement effectués. Si un test réel sur smartphone n'a pas été effectué, ne pas annoncer qu'il est réussi.
- Demander la validation du propriétaire sur son téléphone avant de passer à la production.

Nom de fichier suggéré : `MediSnap-Vigilance-Accueil-test.apk`.

## 9. Mise à jour définitive de MediSnap sur Google Play Store

Le propriétaire ne souhaite pas créer une nouvelle application. Il veut mettre à jour la fiche MediSnap existante, puis **valider lui-même la publication finale**.

Console fournie par le propriétaire :
https://play.google.com/console/u/2/developers/4652607001020208533/app/4972379179316838428/app-dashboard

### 9.1 Vérifier l'existant

Avec un accès explicitement autorisé :

- Vérifier l'identifiant de l'application de production : `com.aistudio.medisnap.medapp`.
- Relever le nom de version et le code de version actuellement présents.
- Relever le plus grand versionCode déjà utilisé dans les artefacts importés et les différentes pistes, pas uniquement celui de la dernière version de production.
- Vérifier l'état de publication, les exigences de compte, les éventuelles actions requises et les déclarations existantes.
- Consulter les informations d'intégrité et de signature, et identifier le certificat de la clé d'importation attendue.
- Vérifier les exigences officielles Google Play applicables à la date de préparation, notamment cible Android, formats, permissions, contenu santé et sécurité des données.
- Ne pas inventer le numéro de version si la console n'est pas accessible ; demander au propriétaire les renseignements manquants.

### 9.2 Préparer la bonne compilation de production

- Conserver strictement le package de production existant. Ne pas soumettre le package de la variante de test.
- Choisir un versionCode supérieur au plus grand code déjà utilisé dans Play Console et un versionName cohérent.
- Générer un Android App Bundle AAB signé avec la clé d'importation légitime.
- Vérifier que le certificat de signature de l'AAB correspond au certificat d'importation attendu par Play Console, en distinguant clé d'importation et clé de signature d'application.
- Si la clé d'importation est introuvable, ne pas créer une nouvelle identité de production de sa propre initiative : expliquer la procédure officielle appropriée au propriétaire et attendre son accord.
- Utiliser des secrets CI protégés ou la signature locale du propriétaire. Ne jamais demander de mot de passe de signature dans le chat, ni publier de fichier keystore, de jeton ou de clé privée dans GitHub.
- Vérifier la configuration Firebase de production, la compatibilité des services et des fonctions, ainsi que l'absence de paramètres de démonstration involontaires.
- Tester l'installation comme mise à jour de la version précédente, idéalement via la piste de test interne de Google Play, et vérifier la conservation des données et réglages.
- Vérifier les migrations de base de données, les accès aux données chiffrées, les notifications, le scanner OCR et la stabilité.
- Préparer une procédure de retour arrière tenant compte des contraintes de versionCode et de l'impossibilité éventuelle de rétrograder un schéma de base de données.

### 9.3 Contrôles supplémentaires avant publication

Vérifier sur le projet réel, sans supposer que tous ces éléments sont conformes :

- L'exactitude de la description Play Store et de la politique de confidentialité, notamment le traitement éventuel de photos par Gemini et les sauvegardes Android.
- Les déclarations liées à la santé, à la sécurité des données et aux permissions demandées.
- La nécessité et l'éligibilité des permissions de notifications et d'alarmes exactes ; ne pas sacrifier les rappels existants sans solution documentée.
- La protection des données de santé dans les sauvegardes, fichiers, journaux, publicités et services tiers.
- L'absence de génération automatique d'une posologie non lue sur un document ou non confirmée par l'utilisateur, y compris dans les fonctionnalités préexistantes.
- La disponibilité d'une revue qualifiée des informations médicales sensibles.
- Les droits de réutilisation des contenus et images.
- Les exigences réglementaires potentiellement applicables, sans prétendre disposer d'une certification non obtenue.
- Les éventuels blocages de compte ou demandes de Play Console, notamment le statut de professionnel si la console le réclame.

Si une anomalie critique ou un élément bloquant subsiste, le corriger dans le projet ou demander une décision au propriétaire avant une mise en production.

### 9.4 Préparer et soumettre la version

- Préparer les notes de version en français, conformes aux fonctionnalités réellement livrées.
- Construire le fichier AAB, vérifier sa signature et fournir le fichier ou l'artefact de CI au propriétaire.
- Préparer une version de test interne avec autorisation si nécessaire, réaliser les vérifications, puis préparer la mise à jour de production dans la fiche existante.
- Vérifier les erreurs et avertissements de Play Console avant de proposer la validation.
- Laisser la version à l'état de brouillon ou à l'étape de validation convenue. **Ne pas déclencher la publication en production, soumettre à examen ou accepter une déclaration au nom du propriétaire sans son autorisation explicite.**
- Si l'accès à Play Console ou à la signature n'est pas disponible, fournir une procédure pas à pas et les fichiers réels qui ont pu être générés, en distinguant clairement ce qui reste à faire.
- Ne jamais présenter la mise à jour comme disponible sur le Play Store avant que son état ne soit vérifié.

Proposition de notes de version à adapter aux fonctionnalités effectivement présentes :

```text
Nouveau : MediSnap Vigilance
• Catalogue des médicaments signalés par des sources de référence.
• Informations de vigilance directement sur vos médicaments.
• Accès aux publications originales et actualisation des données.
• Améliorations de la stabilité et de l'expérience utilisateur.
```

## 10. Tests d'acceptation complémentaires

Le module n'est pas considéré comme terminé tant que les exigences applicables suivantes ne sont pas vérifiées. Les tests doivent utiliser des données isolées et ne pas déclencher de notifications médicales fictives en production.

| ID | Scénario | Résultat attendu |
|---|---|---|
| C01 | Premier lancement, aucun traitement | Catalogue public consultable |
| C02 | Bilan de référence importé | Couverture et nombre d'entrées vérifiables, année affichée |
| C03 | Image inexistante | Pictogramme neutre, aucun visuel trompeur |
| C04 | Entrée applicable à un médicament déjà enregistré | Badge sur sa ligne d'accueil, sans nouveau scan |
| C05 | Générique correctement identifié | Même correspondance documentée que la spécialité pertinente |
| C06 | Forme ou voie non concernée | Pas d'alerte confirmée injustifiée |
| C07 | Lot ou autre condition indispensable inconnue | Badge « À vérifier » |
| C08 | Avis Prescrire seul | Présentation distincte d'une interdiction officielle |
| C09 | Alerte officielle prioritaire documentée et correspondance confirmée | Indicateur rouge et lien vers la source |
| C10 | Plusieurs alertes pour le même médicament | Détails accessibles, indicateur pertinent, compteurs exacts |
| C11 | Nouvelle édition validée | Catalogue et badges personnels mis à jour sans recompilation |
| C12 | Entrée retirée d'une édition | Historique conservé, pas de garantie de sécurité |
| C13 | Source indisponible ou instantané invalide | Dernières données valides conservées, statut visible |
| C14 | Mode hors connexion | Catalogue et dernières correspondances accessibles |
| C15 | Changement de profil | Aucune fuite de correspondances entre profils |
| C16 | Suppression ou modification d'un médicament personnel | Recalcul sans badge obsolète |
| C17 | Nouvelle alerte déjà notifiée | Pas de doublon pour la même révision |
| C18 | Mode sombre, grands textes et TalkBack | Libellés et icônes accessibles |
| C19 | APK de test installé à côté de la production | Pas d'écrasement ni de mélange des données |
| C20 | Mise à jour via une piste Play de test appropriée | Données et fonctionnalités existantes préservées |
| C21 | AAB de production vérifié | Package et certificat attendus, versionCode acceptable |
| C22 | Identifiants ou services de production manquants | Blocage explicite, aucun faux succès |

## 11. Ordre de travail complémentaire et livrables

Appliquer les phases du premier prompt en intégrant les compléments ci-dessus dans cet ordre :

1. Auditer ce qui existe déjà et établir une matrice des exigences : réalisé, incomplet, manquant.
2. Finaliser le catalogue complet, sa vérification et son instantané initial.
3. Finaliser les illustrations, les icônes, les fiches et les filtres.
4. Relier le catalogue aux médicaments personnels et à chaque ligne de l'accueil.
5. Vérifier la mise à jour automatisée de bout en bout, y compris l'actualisation des indicateurs personnels.
6. Exécuter les tests automatisés et générer un APK de test installable.
7. Soumettre cet APK au propriétaire pour validation sur son smartphone.
8. Préparer l'AAB définitif signé avec les paramètres vérifiés de Google Play Console.
9. Préparer la release et sa documentation sans publier en production à la place du propriétaire.

En plus des livrables du premier prompt, fournir :

- Rapport de couverture du catalogue et liste des sources vérifiées.
- Preuve de fonctionnement de la veille ou distinction claire entre simulation et service cloud réellement configuré.
- Captures ou démonstration de la liste complète, d'une fiche détaillée, des indicateurs de l'accueil et des médicaments personnels concernés, avec données de démonstration non sensibles.
- Rapport des tests C01 à C22 indiquant réussite, échec, non exécuté ou non applicable avec justification.
- Commit GitHub et liste des changements, sans écrasement du travail existant.
- APK de validation réellement disponible.
- AAB signé uniquement si les paramètres et la clé de production légitime sont disponibles.
- Notes de version, instructions de déploiement, checklist des vérifications Play Console et liste précise des actions restant au propriétaire.

**Critère final :** l'utilisateur doit pouvoir ouvrir MediSnap, consulter le catalogue sourcé avec une petite illustration par médicament, repérer immédiatement dans sa propre liste les médicaments concernés par une information de vigilance et bénéficier de mises à jour régulières. Le propriétaire doit pouvoir tester l'APK et valider lui-même la mise à jour de l'application existante sur Google Play.

Ne pas prétendre avoir développé, testé, signé, déployé ou publié une fonctionnalité si l'opération n'a pas été réalisée et vérifiée.
