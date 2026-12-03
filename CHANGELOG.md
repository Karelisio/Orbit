# Changelog

Source des notes affichées dans Réglages → Mises à jour à chaque nouvelle
version. Ajouter une puce sous « Non publié » avant de commiter un
changement visible par l'utilisatrice ; le workflow CI archive
automatiquement cette section sous le numéro de version à chaque release et
la vide.

## Non publié
- Orbit 2.0 : l'appli est entièrement réécrite, plus fluide et plus rapide, avec les couleurs du fond d'écran (Material You) et de nouvelles animations.
- Rien à refaire après la mise à jour : l'espace, le lien Wenn et les widgets déjà posés sont repris automatiquement.
- Nouvel accueil à la première installation et nouvelle page Réglages → Autorisations : notifications, alarmes exactes, installation des mises à jour, batterie sans restriction. À vérifier une fois après la mise à jour, surtout sur Honor, pour que les rappels sonnent.
- Widgets redessinés : fond en dégradé aux couleurs du thème (clair ou sombre), en-tête avec un résumé (« 2 restantes », « 3 aujourd'hui ») et un bouton rond pour ouvrir Orbit. Les tâches se cochent directement depuis le widget Tâches. Calendrier, Tâches, Fusion et Journal se mettent à jour même appli fermée.
- Calendrier : la petite pastille des tâches à faire, au-dessus du numéro du jour, prend la couleur de la personne concernée (gris pour « Ensemble »).
- Rappels plus fiables : ils sonnent à l'heure, appli fermée comme après un redémarrage du téléphone.

## v1.1.1 — 2026-12-02
- Prépare l'arrivée d'Orbit 2.0 : le téléphone garde de côté son appairage et le lien Wenn pour que la prochaine grande version les reprenne sans rien ressaisir. Ouvrir cette version une fois suffit.

## v1.1.0 — 2026-12-02
- Orbit ne dépend plus de Supabase : les données passent par un serveur dédié, plus rapide et qui fonctionne hors connexion (les modifications partent dès le retour du réseau, et l'autre téléphone est prévenu tout de suite).
- Plus d'e-mail de connexion : on relie un téléphone avec un code à 6 chiffres. Après la mise à jour, chacun·e saisit une fois le code de récupération reçu.
- Le cycle vient maintenant directement de Wenn : dans Wenn → Réglages → « Lier à Orbit », copier le jeton, puis le coller dans Orbit → Réglages. Le widget se met à jour dès qu'une saisie est faite dans Wenn.
- Réglages : « Lier mon/ma partenaire », « Relier un autre de mes téléphones » et « Délier ce téléphone ». L'image de thème se choisit maintenant sur chaque téléphone.

## v1.0.40 — 2026-09-30
- « Ensemble depuis » compte maintenant des durées pleines : ensemble depuis le 15 décembre, on voit « 9 mois, 15 jours » le 30 septembre (et plus « 1 an, 15 jours »).
- Plus rien ne manque dans les très longues listes (au-delà de 1000 éléments, par exemple plusieurs années d'historique de cycle) : tout est maintenant chargé.
- Une saisie faite dans Wenn (règles ajoutées, modifiées ou effacées) apparaît maintenant tout de suite dans le calendrier et le widget calendrier d'Orbit, sans avoir à redémarrer Orbit.
- Widget cycle de l'accueil : pendant les règles, il affiche bien « Règles en cours » (il annonçait « Prochaines règles dans 26 j »), et quand la date prévue est passée sans nouvelles règles, il affiche « Règles en retard » (au lieu de « Règles en cours »).
- Calendrier (app et widget) : les règles seulement prévues s'affichent maintenant avec un petit rond vide, et celles vraiment enregistrées dans Wenn avec un point plein (les deux étaient identiques).
- Un événement « toute la journée » (un anniversaire par exemple) reste affiché dans les prochains événements (accueil et widgets) jusqu'au soir, au lieu de disparaître dès 9 h ou d'annoncer « dans 365 j ». Un anniversaire du 29 février apparaît le 28 les années non bissextiles.
- Widgets Fusion et Journal : « Demain à 10:00 », « Hier », « Il y a 3 j »… se mettent à jour tout seuls au fil des heures, même app fermée (ils restaient figés jusqu'à la prochaine ouverture d'Orbit), le widget Fusion passe tout seul à l'événement suivant une fois le premier passé, et les dates sont en français (« 12 oct. »).
- Les widgets ne sont plus reconstruits en boucle pendant que l'app est ouverte (moins de batterie), et ne passent plus un court instant au violet par défaut à l'ouverture de l'app.
- Un lien du widget calendrier avec une date invalide ouvre simplement le calendrier (au lieu de l'écran d'erreur).
- En voyage à l'ouest de la France (Amériques…), les dates choisies (échéances, sélecteur de date, dépenses, jour sélectionné dans le calendrier) ne s'affichent plus avec un jour de décalage.
- Connexion plus sûre : le lien reçu par e-mail ne fonctionne plus que sur le téléphone qui l'a demandé (l'ouvrir depuis l'appli mail de ce téléphone), et un message clair s'affiche s'il a expiré ou s'il est ouvert ailleurs. Rien ne change si tu es déjà connecté·e.
- Sans connexion, une tâche cochée ou un élément supprimé (tâche, dépense, note, événement) revient tout de suite à sa place, avec un petit message « … vérifie ta connexion » (avant : il disparaissait, puis revenait plus tard sans explication).
- Budget : les montants sont calculés au centime près et affichés à la française (« 1 234,50 € ») ; plus de « Tu dois 0.00 € » quand vous êtes en fait à jour. Supprimer une dépense, une tâche, une note ou un événement demande maintenant confirmation.
- Tâches récurrentes : cocher une tâche en retard la reporte directement à sa prochaine échéance (au lieu d'avancer d'un seul cran à chaque fois). Appuyer deux fois sur Entrée ne crée plus la même tâche en double.
- Widgets Calendrier et Tâches : sur les téléphones qui s'en servent, leur taille par défaut correspond enfin à la grille prévue (Calendrier : 4 lignes au lieu de 5, Tâches : 1 ligne au lieu de 2).
- Après une déconnexion ou en quittant l'espace, plus rien du couple ne reste sur le téléphone : l'app ne réaffiche plus l'ancien espace hors connexion, les widgets se vident et les rappels ne sonnent plus.
- Premier lancement : l'écran d'accueil explique maintenant que l'espace se crée depuis le téléphone de la personne dont le cycle est suivi dans Wenn (elle en devient la titulaire), l'autre le rejoignant avec le code.
- Si une image de thème a été choisie (dans Wenn ou sur un autre appareil), Réglages → « Couleurs de l'app » permet maintenant de revenir, sur ce téléphone, aux couleurs du fond d'écran (pour l'app comme pour les widgets).
- Réglages : si la copie du code d'invitation (ou d'un rapport de fermeture) échoue, un message le dit au lieu de ne rien faire.

## v1.0.39 — 2026-09-30
- Supprimer l'espace (Réglages → Couple lié, côté titulaire) prévient maintenant clairement que tout l'historique de cycle de Wenn est effacé aussi, conseille d'exporter une sauvegarde avant, et demande de taper SUPPRIMER pour confirmer.
- Prochaines règles (widget cycle, calendrier) : un spotting n'est plus pris pour un début de règles (il pouvait décaler la date prévue d'environ deux semaines), et un cycle inhabituel isolé ne fausse plus la durée de cycle prise en compte.
- L'app ne se recharge plus d'elle-même de temps en temps (écran « Chargement... » qui faisait perdre une saisie en cours), et se remet à jour en silence quand on revient dessus.
- Rappels d'événements : ils sonnent maintenant sur les deux téléphones (plus seulement sur celui qui a créé l'événement), suivent les modifications et suppressions faites par l'autre, reviennent chaque année pour les anniversaires, et se remettent en place tout seuls sur un nouveau téléphone.
- Une dépense, une tâche, un événement ou une note supprimés par l'un disparaissent maintenant aussi tout de suite chez l'autre (ils restaient affichés jusqu'au redémarrage de l'app), et tout se remet à jour quand on revient sur l'app.
- « Jours ensemble » : le/la partenaire peut maintenant aussi enregistrer la date de mise en couple (elle n'était en fait jamais sauvegardée de son côté), et un message s'affiche si l'enregistrement échoue.
- Rejoindre avec un code d'invitation marche même si le clavier ajoute des majuscules (le code était alors refusé).

## v1.0.38 — 2026-09-24
- Voile des widgets adouci : la couleur dynamique du fond est maintenant lavée sur toute la tuile (avant : seulement en bas), pour un rendu plus doux et uniforme.

## v1.0.37 — 2026-09-24
- Les widgets suivent maintenant un changement de fond d'écran instantanément, même app fermée (avant : jusqu'à 30 min) — l'app et les widgets utilisent directement les couleurs du système Android plutôt qu'un calcul, donc ne peuvent plus jamais afficher des teintes différentes entre eux.

## v1.0.36 — 2026-09-24
- Les widgets suivent enfin un changement de fond d'écran sans avoir à ouvrir Orbit : ils recalculent eux-mêmes les couleurs, au plus tard dans la demi-heure (tout de suite si tu ouvres l'app ou déplaces le widget). Si tu as choisi une image de thème dans l'app, elle reste prioritaire, comme avant.

## v1.0.35 — 2026-09-22
- Nouveau réglage dans Réglages → Widgets : taille du texte des widgets Tâches, Fusion et Journal (Petite/Normale/Grande), pour corriger toi-même quand l'ajustement automatique ne convient pas à ton lanceur d'écran d'accueil (ex. Smart Launcher, où le widget Fusion redevenait trop grand).

## v1.0.34 — 2026-09-22
- Taper sur un jour du calendrier ayant le point "tâche" affiche maintenant les tâches en attente de ce jour (avec case à cocher et bouton de modification), comme pour les événements.

## v1.0.33 — 2026-09-22
- Un 🎂 remplace le point coloré d'un anniversaire dans le calendrier (app et widget) — ce point pouvait être rouge par coïncidence (même couleur par défaut que le point "règles"), d'où la confusion.
- Le calendrier affiche maintenant un point pour les tâches en attente, au-dessus du numéro du jour (dans l'app et dans le widget Calendrier).
- Le widget Calendrier affiche enfin les rendez-vous, tâches et jours de règles en naviguant sur les mois à venir (jusqu'à 12 mois), au lieu de rester vide dès qu'on quittait le mois en cours.

## v1.0.32 — 2026-09-21
- Corrige (pour de bon) le widget calendrier encore marron chez certaines : un cas de rendu raté (grille du mois complexe, plus exposée qu'un widget simple) faisait retomber la tuile sur un fond transparent, que le lanceur repeignait alors avec sa propre couleur système au lieu de la couleur violette de l'app.

## v1.0.31 — 2026-09-21
- Widgets Tâches, Fusion et Journal : la taille du texte s'adapte maintenant à la hauteur réellement accordée par le lanceur, au lieu de rester minuscule dans une tuile plus grande que le minimum.
- Tâches : ajout d'un bouton ✏️ pour modifier une tâche existante (titre, assignation, échéance, récurrence) — jusqu'ici seules la coche et la suppression étaient possibles.
- Supprime le menu de sélection de texte qui apparaissait au long appui sur une tâche (comportement natif involontaire, pris pour un bug) : l'édition passe maintenant par le bouton ✏️.

## v1.0.30 — 2026-09-21
- Les widgets suivent maintenant le passage clair/sombre du téléphone tout seuls, même app fermée : ils restaient jusqu'ici figés sur le thème actif au dernier lancement d'Orbit, et il fallait ouvrir l'app pour qu'ils se remettent à jour.

## v1.0.29 — 2026-09-21
- Les widgets reprennent enfin les couleurs de l'app (celles tirées du fond d'écran) : leur fond suivait en réalité la palette Material du téléphone, qui pouvait être complètement différente — d'où un widget marron sur une app violette.
- Widgets Fusion et Journal : ils se posent maintenant sur une seule ligne de l'écran d'accueil, au lieu de réclamer deux ou trois lignes entières et de laisser un grand vide sous le texte.
- Les widgets Fusion et Journal se redimensionnent à nouveau à la main : une limite de taille maximale plus petite que leur taille réelle désactivait carrément les poignées.
- Taper un jour du widget calendrier ouvre ce jour même quand l'app était complètement fermée (jusqu'ici le jour n'était pris en compte que si l'app tournait déjà en arrière-plan, sinon on retombait sur l'accueil).

## v1.0.28 — 2026-09-21
- Widgets Fusion et Journal : texte légèrement plus petit, et nouvelle tentative pour que la taille par défaut soit plus compacte sur les téléphones où elle restait trop grande.

## v1.0.27 — 2026-09-21
- Corrige les bandes blanches sur les côtés de l'app sur les écrans plus larges que prévu (une limite de largeur héritée d'un rendu web, inutile dans l'appli installée).

## v1.0.25 — 2026-09-21
- Widgets Fusion et Journal : marge de sécurité supplémentaire en bas (toujours coupés sur certains téléphones malgré le fix précédent).
- Corrige (vraiment) le clic sur un jour du widget calendrier : la navigation vers ce jour ne se propageait pas si l'app tournait déjà, elle restait sur aujourd'hui.

## v1.0.24 — 2026-09-21
- Corrige le bas de la dernière ligne du widget Fusion coupé (les lettres avec jambage comme "j" étaient tronquées) : sa taille par défaut était devenue trop petite pour son propre contenu.
- Corrige le clic sur un jour du widget calendrier qui n'ouvrait plus ce jour précis dans l'app depuis la dernière mise à jour.

## v1.0.23 — 2026-09-21
- Widgets Fusion et Journal : redevenus redimensionnables (une taille minimale trop stricte les bloquait à leur taille par défaut), et plafonnés pour ne plus être proposés en trop grand par défaut.

## v1.0.22 — 2026-09-21
- Corrige (pour de bon) le texte des widgets calendrier et Journal illisible en thème sombre : le fond suit maintenant la même donnée que la couleur du texte, au lieu du thème du téléphone qui pouvait différer du thème choisi dans l'app.
- Widgets Fusion et Journal plus compacts : moins d'espace vide en haut et en bas à leur taille par défaut.

## v1.0.21 — 2026-09-21
- Corrige le texte du widget calendrier illisible en thème sombre (couleurs qui ne suivaient pas un changement de thème, seulement les données affichées).
- Nouveau widget "Journal" : affiche la dernière note du journal.
- Le widget "Fusion" affiche maintenant aussi la dernière note du journal, en plus du calendrier et des tâches.

## v1.0.20 — 2026-09-21
- Corrige les cases du widget calendrier qui s'affichaient noires/marron au lieu du quadrillage discret prévu.
- Dégradé du widget calendrier : le blanc n'apparaît plus qu'à la toute fin, moins présent qu'avant.
- Le widget calendrier affiche maintenant jusqu'à 2 événements empilés par jour, au lieu d'un seul.
- Un réglage propose d'autoriser "Alarmes et rappels" si besoin, pour que les rappels d'événements sonnent même app fermée (avant, ils pouvaient attendre la réouverture de l'app).
- L'icône de notification est maintenant celle d'Orbit, plus une icône générique.

## v1.0.19 — 2026-09-21
- Taper sur un jour du widget calendrier ouvre maintenant l'app directement sur ce jour, au lieu de l'accueil.
- Widget calendrier : les jours de règles (Wenn, prédites ou enregistrées) s'affichent discrètement, désactivable dans Réglages → Widget calendrier (comme dans le calendrier de l'app).
- Widget calendrier plus joli : fond en dégradé Material You comme le reste de l'app, sous-titre avec la date du jour, et léger quadrillage entre les jours.

## v1.0.18 — 2026-09-21
- L'app ne peut plus se fermer toute seule à cause d'un widget : le rafraîchissement des widgets tourne dans le processus de l'app, et une erreur d'affichage y emportait l'app entière. Il est maintenant isolé — au pire un widget n'est pas rafraîchi tout de suite.
- Si l'app se ferme malgré tout de façon inattendue, Réglages affiche au redémarrage un rapport à copier/envoyer (jusque-là, la fermeture ne laissait aucune trace).

## v1.0.17 — 2026-09-21
- Widget calendrier vide et qui n'ouvrait plus l'app : agrandi, il dépassait la taille d'image autorisée pour un widget et Android refusait alors tout l'affichage. La grille est désormais faite de vraies cases, sans image géante.
- Widget calendrier plus lisible : texte de taille constante quelle que soit la taille de la tuile (avant, plus le widget était grand, plus le texte grossissait et se coupait), et titres d'événements tronqués proprement avec « … ».
- Le clic fonctionne désormais sur toute la tuile pour ouvrir l'app (les flèches gardent la navigation par mois).

## v1.0.16 — 2026-09-21
- Budget : le sens du solde était inversé — l'app affichait « ton/ta partenaire te doit » alors que c'était à toi de rembourser (et inversement).
- Les rappels d'un événement qu'on retire ne sonnent plus : seuls les rappels de la nouvelle liste étaient annulés, les anciens restaient programmés.
- Un rappel de plusieurs jours annonçait « demain » dans la notification, et un rappel personnalisé s'affichait « 4320 min avant » au lieu de « 3 jours avant ».
- Widgets en thème sombre : le texte clair se retrouvait sur le fond clair de la tuile, donc illisible — fond et texte suivent maintenant la même palette.
- La barre noire en haut de l'écran disparaît (un masquage de la barre d'état, resté du mode plein écran annulé, la faisait réafficher en surimpression).
- Une dépense créée après minuit n'est plus datée de la veille.
- L'app et les widgets partagent enfin les mêmes données en mémoire : un ajout se voit instantanément des deux côtés, avec deux fois moins de requêtes réseau.
- Changer de mois dans le calendrier ne recharge plus tout l'historique de cycle à chaque fois.

## v1.0.15 — 2026-09-20
- Le calendrier affiche maintenant aussi les règles prédites (pas seulement celles déjà enregistrées dans Wenn), y compris sur les mois suivants.

## v1.0.14 — 2026-09-20
- Corrige la bande sombre qui apparaissait sous la barre d'état sur certains appareils (le fond derrière l'horloge/les icônes système ne correspondait pas au reste de l'en-tête), et laisse un peu plus d'air en haut de l'écran.
- Ajoute le logo Orbit à côté du titre sur l'accueil, et remplace l'icône fleur du widget cycle par le logo Wenn.

## v1.0.13 — 2026-09-20
- Anniversaires : les événements de catégorie "Anniversaire" (ou avec l'option "Se répète chaque année" activée) comptent désormais chaque année automatiquement, sans avoir à les recréer.
- Ajout/modification instantanés : créer un événement, une tâche, une dépense ou une note se reflète immédiatement dans l'app et sur les widgets, sans attendre un aller-retour réseau.
- Widget calendrier : la couleur des pastilles suit bien la personne assignée à chaque rendez-vous (comme dans l'app).

## v1.0.12 — 2026-09-20
- Barre d'état : corrige le contenu masqué/collé sous l'horloge et les icônes système sur Android 15 (affichage bord à bord imposé par défaut).
- Lancement hors ligne : l'app affiche immédiatement les dernières données connues (couple, événements, tâches, budget, journal) même sans réseau, au lieu d'un écran de chargement bloqué. Créer/modifier reste impossible hors ligne (réessaie une fois connecté·e) — pas de file d'attente de synchronisation automatique pour l'instant, afin d'éviter tout risque de doublon sur des données partagées à deux.

## v1.0.11 — 2026-09-20
- Ajout d'une heure de fin optionnelle sur les événements du calendrier (affichée en plage "début–fin").
- La couleur d'un événement suit maintenant la personne assignée (toi et ton/ta partenaire avez chacun une couleur fixe) plutôt que la catégorie, quand il n'est pas assigné "Ensemble".

## v1.0.10 — 2026-09-20
- Corrige l'ajout de tâche qui échouait silencieusement (l'erreur s'affiche maintenant si l'enregistrement échoue).
- Remplace les derniers menus déroulants natifs (heure/minute d'un événement, unité de rappel, mois/année) par des contrôles maison, pour éviter le même bug d'affichage cassé que sur les anciens sélecteurs de date.
- Le sélecteur de date permet de choisir l'année directement (saisie) et le mois en un clic, sans avoir à cliquer mois par mois.
- Widget calendrier : rendu à la taille réelle du widget, ne devient plus flou/pixelisé en l'agrandissant.

## v1.0.9 — 2026-09-20
- Récurrence des tâches à intervalle libre (tous les X jours/semaines/mois, plus limité aux presets fixes).
- « Ensemble depuis » affiche maintenant années, mois et jours (plus seulement un nombre de jours).
- Corrige le bug d'affichage cassé en créant/modifiant un événement (date/heure) dans le calendrier.
- Les événements sont assignables (Ensemble / Moi / Partenaire), comme les tâches.
- Catégories d'événements personnalisables : le couple peut en créer de nouvelles à la volée.
- Rappels d'événements modulables : plus de préréglages, et un rappel personnalisé (minutes/heures/jours).
- Widget calendrier repensé : le titre du premier événement du jour s'affiche dans une pastille colorée.
