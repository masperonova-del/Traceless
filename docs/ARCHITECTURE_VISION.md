# TRACELESS — Vision et architecture hybride

**Statut :** architecture cible validée, en cours de conception  
**Branche :** `feature/traceless-hybrid-architecture`  
**Principe directeur :** confidentialité numérique et maîtrise de l'empreinte numérique, avec traitement local prioritaire.

## 1. Mission du produit

TRACELESS est un assistant de confidentialité numérique pour Android. Il aide la personne à comprendre et réduire son exposition en ligne, à gérer les données personnelles qu'elle a publiées ou confiées à des services, et à automatiser les démarches de protection et de suppression qu'elle est autorisée à effectuer.

TRACELESS n'est pas défini comme un outil d'audit Wi-Fi, un antivirus universel, un VPN magique ou un outil d'effacement de preuves.

## 2. Résultats attendus pour l'utilisateur

- Découvrir et organiser les comptes, profils, publications et informations personnelles que l'utilisateur choisit de rechercher.
- Préparer et, lorsque les plateformes le permettent, exécuter des demandes de suppression de comptes, publications, commentaires ou données personnelles.
- Suivre chaque demande : à préparer, envoyée, en attente, acceptée, refusée ou vérifiée.
- Distinguer la suppression chez une plateforme, la désindexation d'un moteur de recherche et la disparition d'une copie détenue par un tiers.
- Réduire le pistage et l'exposition réseau au moyen de protections Android prises en charge et expliquées.
- Automatiser les tâches réversibles et autorisées, avec confirmation explicite pour les actions irréversibles ou engageant un compte externe.

## 3. Architecture cible : hybride et local-first

### A. TRACELESS Android
- Interface et contrôle par l'utilisateur.
- Diagnostic local et exécution des protections Android autorisées.
- Coffre local chiffré pour les éléments que l'utilisateur choisit d'enregistrer.
- Historique local des actions, exportable et supprimable par l'utilisateur.
- Fonctionnement hors ligne pour les diagnostics et protections locales disponibles.

### B. TRACELESS Cloud
- API minimale pour les opérations nécessitant une connexion ou une intégration externe.
- Gestion des connecteurs vers les plateformes, uniquement via leurs API officielles ou leurs parcours de suppression autorisés.
- File d'opérations et suivi d'état sans conservation inutile des contenus personnels.
- Authentification adaptée, limitation de débit, protection contre les abus, secrets côté serveur et journalisation technique minimisée.
- Aucun jeton privilégié ou secret fournisseur intégré dans l'APK.

### C. TRACELESS Intelligence
- Moteur d'orchestration : comprend la demande, identifie les étapes possibles et explique les limites.
- Classification des données à partir des informations explicitement fournies ou autorisées par l'utilisateur.
- Planification des démarches de suppression et vérification des résultats.
- Assistance explicative facultative à partir de résumés minimaux, sans envoyer le contenu brut par défaut.
- L'IA ne décide pas qu'une personne a commis un crime et ne déclenche pas une surveillance secrète sur la base de mots-clés.

## 4. Modules fonctionnels

| Module | Responsabilité |
|---|---|
| CORE | Cycle de vie, orchestration, permissions et politiques de confidentialité |
| IDENTITY | Comptes, profils et identité numérique gérés par l'utilisateur |
| FOOTPRINT | Inventaire des traces numériques découvertes avec autorisation |
| ERASER | Démarches de suppression et suivi des résultats |
| GHOST | Coffre chiffré et gestion des données temporaires choisies par l'utilisateur |
| LIVE | Détection en temps réel des événements de sécurité pertinents sur l'appareil |
| NETWORK PRIVACY | Réduction du pistage et configuration de confidentialité réseau compatible Android |
| INTELLIGENCE | Analyse, explication et planification des actions |
| AUTOMATION | Exécution des tâches autorisées, avec confirmations adaptées |
| AUDIT | Vérification technique, transparence et rapports |

## 5. Règles de confidentialité non négociables

1. Pas de collecte cachée des recherches, mots-clés ou contenus privés.
2. Pas de sauvegarde secrète inaccessible à l'utilisateur.
3. Pas d'envoi cloud sans information claire et base fonctionnelle explicite.
4. Minimisation des données : ne transmettre que ce qui est indispensable à l'opération choisie.
5. Coffre GHOST chiffré et contrôlé par l'utilisateur ; règles de conservation visibles.
6. L'utilisateur peut consulter, exporter et supprimer les données que TRACELESS conserve.
7. Les journaux techniques ne contiennent pas le contenu des recherches ou des publications.
8. Une alerte automatisée est un signal technique, jamais une preuve de culpabilité.
9. Les demandes légales valides sont traitées selon les obligations applicables ; TRACELESS ne promet pas l'invisibilité ni l'effacement de preuves.
10. Toute action externe indique son destinataire, son effet attendu et son état réel.

## 6. Limites techniques à afficher honnêtement

- TRACELESS ne peut pas supprimer directement une donnée d'un service tiers sans mécanisme officiel, autorisation et accès appropriés.
- Une suppression de compte n'efface pas nécessairement les copies, sauvegardes, captures ou archives indépendantes.
- La désindexation d'un moteur de recherche est différente de la suppression à la source.
- Android et les routeurs peuvent toujours exposer certaines métadonnées réseau. TRACELESS peut réduire certaines formes de pistage, pas garantir une invisibilité absolue.
- Les possibilités de lecture des applications, du réseau et des paramètres varient selon Android, les permissions et les fabricants.

## 7. État réel du dépôt au moment de cette architecture

### Déjà présent
- Application Android Kotlin avec Jetpack Compose, diagnostic local et contrôle HTTPS Cloudflare lancé manuellement.
- Préférences et date de diagnostic conservées localement.
- Backend FastAPI de démonstration avec endpoint de santé ; route d'analyse volontairement désactivée (503).
- Cloudflare Worker prototype avec route de santé et route d'analyse protégée par un jeton serveur.
- Workflow GitHub Actions qui compile un APK debug.

### Présent mais non prêt pour la production
- La passerelle Cloudflare peut transmettre un résumé technique minimal à un fournisseur d'IA ; elle ne constitue pas encore une authentification utilisateur robuste.
- Le jeton statique partagé du Worker ne doit pas être intégré à l'APK.
- Le backend n'a pas encore de comptes, de base de données, de connecteurs de plateformes, de système de demandes de suppression ni de moteur d'empreinte numérique.
- Première fondation GHOST ajoutée sur la branche de travail : coffre local explicite, chiffrement AES-GCM et clé gérée par Android Keystore. un écran GHOST est intégré à la navigation ; les tests de compilation et sur appareil restent à faire.
- LIVE avancé n'est pas implémenté.

### Non vérifié
- Déploiement réel et configuration des secrets du Worker.
- Tests sur appareils Android réels au-delà des éléments consignés dans le dépôt.
- Sécurité, capacité, conformité et disponibilité d'une infrastructure de production.

## 8. Ordre de développement proposé

1. Audit technique et tests de l'application existante ; préserver les fonctions qui marchent.
2. Contrat de données et modèle de confidentialité local-first.
3. Module IDENTITY local : inventaire manuel/importé et coffre chiffré, sans collecte cachée.
4. Module FOOTPRINT : sources et méthodes de découverte transparentes.
5. Module ERASER : premier connecteur officiel de suppression, suivi et vérification.
6. Authentification et API cloud sécurisées ; aucun secret permanent dans l'application.
7. Module GHOST : coffre et politique de rétention contrôlés par l'utilisateur.
8. Module LIVE : alertes de sécurité locales, sans surveillance du contenu des recherches.
9. Automatisation, tests de sécurité, accessibilité et validation sur appareils réels.

**Règle d'ingénierie :** audit avant modification, changements sur branches dédiées, tests et revue avant toute fusion. Ne pas modifier directement `main`.
