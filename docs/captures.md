# Blocage des captures d'écran

Exigence : ENF-SEC-08. Pas de capture, pas d'enregistrement d'écran et pas d'aperçu dans les
applis récentes sur les écrans sensibles (`FLAG_SECURE`).

## Où

- Cycle, selon le réglage (actif par défaut) : onglet Cycle, correction et ajout de règles,
  réglages du cycle, réglages du partage, étape du partage dans la configuration guidée, et
  l'accueil, qui montre la carte du cycle.
- Chez un homme, le résumé partagé par sa partenaire : toujours bloqué, sans réglage (ce sont
  ses données à elle).
- Messagerie et visionneuse de médias : toujours bloquées, sans réglage (ADR 0003).
- Ailleurs (notes, calendrier, réglages) : libre.

## Réglage

Réglages > Captures d'écran, visible seulement chez celle qui suit son cycle. Interrupteur
« Bloquer sur le Cycle » et une aide derrière le « ? » (capture pour l'assistance : couper, faire
la capture, réactiver). Rangé dans `EtatProfils.captures`, donc dans la sauvegarde. Règle dans
`ProtectionCaptures` (`:core:profil`).

## Code

`EcranProtege(actif)` (`:core:designsystem`) : un écran le compose, la fenêtre reste protégée tant
qu'au moins un écran le demande. Le compte évite qu'un fondu de navigation entre deux écrans
protégés (Cycle vers Messages) retire la protection. Dialogues et menus héritent du drapeau
(`SecureFlagPolicy.Inherit`).

## Essais (émulateur Android 13, 2026-11-30)

- Accueil, Cycle et Messages : fenêtre `SECURE` ; Réglages et Notes : libre.
- Réglage coupé : Cycle et accueil libres ; réactivé : Cycle de nouveau protégé.
- Applis récentes après un départ depuis l'accueil protégé : vignette blanche.
- Pas encore essayé sur l'OPPO (Android 13) ni le S25+.

## Pas couvert

Les notifications du cycle et l'écran de verrouillage du téléphone ne passent pas par la fenêtre de
l'appli : `FLAG_SECURE` ne s'y applique pas.
