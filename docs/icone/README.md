# Icône de l'application

Variante retenue par Yassine le 2026-12-03 : « Deux C enlacés », deux moitiés de cœur (une blanche,
une rose) qui s'enlacent sur un dégradé lavande. Dessin fait à la main, sans ressource extérieure.

- `icone-cocooning.svg` : source complète, grille de 108 x 108 des icônes adaptatives.
- `app/src/main/res/drawable/ic_launcher_background.xml` : fond (dégradé #7C5FD6 vers #4E35A3).
- `app/src/main/res/drawable/ic_launcher_foreground.xml` : premier plan (#FFFFFF et #F5A3C4, trait de 8).
- `app/src/main/res/drawable/ic_launcher_monochrome.xml` : icône thématique d'Android 13 et plus.
- `app/src/main/ic_launcher-playstore.png` : icône 512 x 512 pour le Play Store (zone visible 72 x 72).

Pas d'icône bitmap par densité : minSdk 30, l'icône adaptative sert partout.
Le dessin tient dans le cercle de sécurité de 66 dp ; toute retouche doit garder cette marge.
