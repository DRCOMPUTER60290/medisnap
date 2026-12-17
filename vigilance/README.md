# MediSnap Vigilance — première phase (non déployée)

Cette branche propose une veille documentaire. **Elle ne constitue pas un système complet de pharmacovigilance, ni un moteur d'alertes critiques validées.**

## Fonctionnement
- Le collecteur Firebase interroge le flux publics EMA et ANSM (https://www.ema.europa.eu/en/news-events/rss-feeds) toutes les six heures. L'accès réseau réel au RSS doit être testé lors de la configuration.
- Les publications sont des titres et liens, pas des diagnostics ni des risques confirmés.
- Les entrées Prescrire ou ANSM validées par un référent qualifié peuvent être ajoutées dans Firestore (voir ci-dessous). L'archive Prescrire 2026 est accessible dans l'écran, sans prétendre qu'elle est la dernière édition.
- Les données du flux sont publiques. Aucun traitement personnel n'est transmis au serveur de veille. Les mentions sont comparées localement. Pas de modification de Room, des sauvegardes WebDAV, de l'OCR ni du schéma des traitements.
- L'écran est accessible depuis le tableau de bord. Le rapprochement par nom est uniquement indicatif. La surveillance en arrière-plan est optionnelle (WorkManager, environ toutes les six heures selon Android). Les notifications sont génériques, sans nom de médicament. Une première récupération ne génère pas de notification.

## Déploiement de test
1. Créer ou sélectionner un projet Firebase de test (Blaze et Firestore nécessaires). Ne pas utiliser un projet clinique en production.
2. Dans `vigilance/functions`, exécuter `npm install` puis `npm test`.
3. Dans `vigilance`, utiliser Firebase CLI: `firebase deploy --only functions:vigilance --project <ID_PROJET_TEST>`. Ne pas remplacer les règles Firestore existantes. Vérifier côté administration que les collections vigilance_internal et vigilance_reviewed n'autorisent aucune écriture client ni lecture non nécessaire. Seul l'endpoint de projection est public; aucun accès direct Firestore n'est nécessaire pour l'app.
4. Exécuter le job Cloud Scheduler une première fois et tester l'URL HTTPS de vigilanceFeed retournée après déploiement. Vérifier schemaVersion=1 et sourceStatus=ok. En cas d'échec, la dernière collecte est conservée.
5. Dans le projet Android, renseigner `VIGILANCE_FEED_URL=https://...` dans le fichier local ~/.gradle/gradle.properties (URL exacte du endpoint sans paramètre). Sans cette propriété, le mode de test récupère directement les flux publics EMA et ANSM et propose trois entrées historiques de Prescrire 2026 clairement identifiées ; il indique les échecs par source. Aucun nom de traitement n'est transmis.
6. Compiler et tester dans Android Studio, notamment avec un appareil Android 7+, les paramètres de notifications, la sauvegarde et le verrouillage biométrique. Le dépôt ne fournit pas de Gradle Wrapper complet ; utiliser l'environnement Android Studio configuré du projet.

## Entrées revues (pas de données patient)
Créer manuellement un document dans vigilance_reviewed via la console administrateur. Champs requis : approved (bool), active (bool), reviewedAt (millisecondes), source ("Prescrire", "ANSM" ou "EMA"), url (HTTPS du domaine source), title, scope (précisions et limites), medicationNames (tableau de noms exacts). publishedAt (millisecondes) est facultatif. La validation doit être faite par une personne qualifiée. Une désactivation retire l'entrée du flux. Aucune entrée médicale fictive n'est fournie.

## Restant avant publication
- Vérifier de bout en bout le RSS, les quotas, les droits de réutilisation, les règles IAM/Firestore et l'accès public sans données privées.
- Vérifier le flux ANSM en conditions réelles ; intégrer la collecte Prescrire automatique et le référentiel BDPM après vérification de leurs mécanismes légaux de collecte.
- Ajouter Gemini en traitement documentaire avec file de validation, puis identifiants CIS/CIP, DCI, voie, dosage, lots vérifiés et migration non destructive ; ne pas assimiler une mention à une alerte confirmée.
- Ajouter le suivi fiable des révisions/rectifications, dédoublonnage persistant et notification des alertes validées, synchronisation incrémentale, FCM, navigation directe depuis la notification, intégration OCR, tableau d'administration, tests UI et validation médicale/réglementaire.
- La première version ne fournit ni détection exhaustive ni assistance thérapeutique. Une publication disparue du flux puis réapparue peut générer un nouveau signal. Les publications accessibles restent consultables indépendamment des notifications. Ne pas utiliser comme canal d'alerte urgent.

## APK test
Le workflow GitHub Actions compile un APK debug avec identifiant `com.aistudio.medisnap.medapp.vigilance.test`, label MediSnap Test, clé debug générée sur le runner (une mise à jour ultérieure peut nécessiter de désinstaller uniquement la version test). Le téléchargement est disponible dans les artefacts du workflow après succès. Aucun secret Firebase n'est fourni ; OCR/assistant Gemini existants peuvent être indisponibles dans cette installation.
