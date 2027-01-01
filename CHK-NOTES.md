# TACTYVO — état du projet (1er janvier 2027)
Éditeur : Sync 30 Numérique. Dépôt Chasmet/TACTYVO, main.
Packages proposés : Play com.sync30.tactyvo ; APK directe com.sync30.tactyvo.direct. Version initiale 0.1.0 / code 1. SDK cible 36.
Application originale Java Android : équipes, joueurs, matchs, chronomètre, mi-temps, import vidéo SAF, repères, export MP4 Media3, statistiques, CSV/JSON, 10 langues et RTL. Données locales. Code PlayTrace non copié ; inspiration conceptuelle uniquement (Roberto Valtancoli, dépôt MIT).
Le canal direct dispose de SkillMajAuto; le canal Play n'installe pas d'APK externe. La mise à jour est validée par package, version et certificat.
APK debug : com.sync30.tactyvo.direct.test, distinct de la future release. Build CI : APK debug + AAB non signé, uniquement pour validation. Le workflow release nécessite 4 GitHub Secrets : TACTYVO_KEYSTORE_BASE64, TACTYVO_STORE_PASSWORD, TACTYVO_KEY_ALIAS, TACTYVO_KEY_PASSWORD. Ne jamais déposer la clé/mots de passe en texte. Conserver la clé sécurisée et séparée de tout APK.
Billing : dépendance Play uniquement, offre saison à configurer et valider avec les coachs. Aucune transaction ni accès payant actif pour ce prototype.
À vérifier : CI, tests appareils réels, import long (90 min), encodage vidéo, changement de langue/RTL, exactitude des traductions, permissions URI, mises à jour signées. Préparer fiche Play, confidentialité, Data safety, IARC, test fermé / interne.

## Résultat CI
Build https://github.com/Chasmet/TACTYVO/actions/runs/53123251439 réussi (commit code 424c7161c9ff250a19d33cc6f7e7c5fc5cb1e71a). Cinq tests unitaires réussis. APK test debug : 5 264 067 octets, signé debug (apksigner vérifié), package com.sync30.tactyvo.direct.test. AAB non signé : 4 721 717 octets. SHA-256 des fichiers vérifiés. Les deux fichiers sont importés dans les dossiers APK/AAB du téléphone et les tailles concordent. Les essais UI et export MP4 réels restent à faire. La clé de production n'est pas provisionnée, aucune release stable ni publication Play.

## 0.2.0 — Retour test utilisateur
Parcours match réorganisé : modes analyse vidéo/direct, lecteur Media3 avec TextureView et contrôles intégrés, boutons d'action immédiats, attribution facultative à l'équipe, ajout de joueur depuis le match, confirmation d'enregistrement et export de toutes les actions. Une action vidéo non synchronisée conserve son timestamp vidéo. Toutes les chaînes ajoutées sont traduites dans les 10 langues existantes. VersionCode 2, mêmes applicationId/flavors. Le test utilisateur de l'APK 0.1.0 a montré un lecteur noir/commandes flottantes et un blocage à la sélection d'un joueur ; la correction doit être confirmée sur Android réel après CI.

## 0.2.1 — Parcours guidé
Après analyse de l’enregistrement utilisateur : nouveau match sans redirection obligatoire vers Équipes, trois écrans Joueurs / Analyser / Résumé et navigation fixe. Lecteur Media3 TextureView conservé depuis 0.2.0, contrôles visibles, positions à 5 s, bouton joueur et actions directes. Résumé MP4 individuel ou toutes actions, synchronisation des repères live séparée, exports de données déplacés dans Résumé. 110 chaînes dans chacune des 10 langues (égalité des clés vérifiée). VersionCode 3. APK de test isolée com.sync30.tactyvo.direct.test2 pour ne pas écraser les installations debug signées avec une autre clé. Packages release inchangés. CI et essai réel du lecteur/export à confirmer.


### Résultat de livraison 0.2.1
CI 53128571565 réussie (9 tests, 0 échec). APK et AAB contrôlés par SHA-256; l'APK est signé en debug et apksigner l'a vérifié. Certificat SHA-256 : 22621fc9dda08cc8f1ca3e209addf9242eeb402809bea40a0355fcf591b3bedd. APK 6 065 919 octets; AAB non signé 5 172 445 octets. Fichiers déposés sur le téléphone dans Sync30/TACTYVO/APK et Sync30/TACTYVO/AAB; tailles vérifiées et copies disponibles dans la bibliothèque. APK test2 à installer à côté de l'ancienne version, données anciennes conservées dans l'ancien package mais non migrées. Pas de publication Google Play, pas de signature de production; test d'import/lecture vidéo et génération/export MP4 sur Android réel restant.

## 0.3.0 – Interface repensée après deuxième test utilisateur
Enregistrement de 87 s : lecteur désormais fonctionnel, mais trop petit et actions nécessitant un long défilement. Refonte claire autour d'un espace de lecture fixe, import direct sans équipe obligatoire, bouton Marquer une action avec feuille temporaire (moment capturé dès le toucher, choix de joueur facultatif et ajout numéro seul), Résumé individualisé, historique séparé, Annuler dernier repère, dédoublonnage par type/joueur/moment. Menus secondaires hors du lecteur (équipes, direct, synchronisation, export, réglages). 128 clés identiques dans les dix langues. VersionCode 4, nom Test 0.3 explicite ; APK debug isolée com.sync30.tactyvo.direct.test3, packages release inchangés. CI et essai réel du nouveau parcours à confirmer.

