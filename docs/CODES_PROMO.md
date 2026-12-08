# Codes promo et parrainage

Les deux passent par le serveur Kilomorph sur OVH (`server/kilomorph/strava.php` + `bonus.php`)
et sa base MySQL. Le compte d'un joueur est son compte Strava : sans Strava relié, pas de code.

## Montants par défaut

| Quoi | Éclats |
|---|---|
| Code d'accueil `BIENVENUE` (créé tout seul à l'installation) | 200 |
| Filleul qui entre le code d'un ami | 300 |
| Parrain, pour chaque filleul | 300 (20 filleuls récompensés au plus) |

Repères : un compagnon de la boutique coûte 600 à 900 éclats, le défi hebdo en rapporte 60.
Les montants du parrainage se changent dans `config.php` (voir `config.example.php`).

## Règles anti-triche (côté serveur)

- Un code promo ne sert qu'une fois par compte Strava ; nombre total d'utilisations et date de
  fin réglables par code.
- Le compte est prouvé par le jeton Strava du joueur, vérifié chez Strava (pas d'identifiant
  envoyé par l'app à croire sur parole).
- Parrainage : un seul parrain par compte, pas son propre code, pas de parrainage croisé, et le
  code d'un parrain s'entre dans les 30 jours après la première connexion Strava.
- 10 codes faux par heure au plus par compte.
- Les éclats attendent sur le serveur (`kilomorph_rewards`) jusqu'à ce que l'app confirme les
  avoir ajoutés : pas de double crédit, et le parrain reçoit les siens à sa prochaine ouverture.

## Créer un code promo (phpMyAdmin)

Onglet SQL de la base, puis par exemple :

```sql
-- 500 éclats, 100 utilisations au plus, valable jusqu'au 31 janvier 2027 (heure UTC)
INSERT INTO kilomorph_promo_codes (code, reward, max_uses, uses, expires_at, active, note, created_at)
VALUES ('NOEL2026', 500, 100, 0, '2027-01-31 23:59:59', 1, 'Noël', NOW());
```

- `code` : en MAJUSCULES, lettres et chiffres seulement (l'app retire espaces et tirets).
  Éviter les codes commençant par `KM` : ce sont les codes de parrainage.
- `max_uses` : `NULL` = illimité.
- `expires_at` : `NULL` = sans fin.
- Désactiver un code : `UPDATE kilomorph_promo_codes SET active = 0 WHERE code = 'BIENVENUE';`
- Qui a utilisé quoi : tables `kilomorph_promo_redemptions` et `kilomorph_referrals`.

## Tables créées par le serveur

`kilomorph_athletes`, `kilomorph_promo_codes`, `kilomorph_promo_redemptions`,
`kilomorph_referral_codes`, `kilomorph_referrals`, `kilomorph_rewards`, `kilomorph_sessions`
(empreinte du jeton Strava, 6 h), `kilomorph_code_failures`. Aucune donnée d'activité Strava.

## Pseudos et amis (social.php)

- À l'installation, le joueur choisit un pseudo (3 à 16 lettres, chiffres, `_ - .`) ; le serveur
  ajoute un code `#XXXX` libre pour ce pseudo (ex. `Yannick#7K2Q`). Le code reste le même si le
  pseudo change, sauf s'il est déjà pris.
- Compte = clé secrète tirée par l'app à l'installation (le serveur ne garde que son empreinte) :
  pas besoin de Strava pour avoir un pseudo.
- Défis › Amis : recherche par début de pseudo (ou `pseudo#code` exact), ajout et retrait d'amis.
  Les autres joueurs ne voient que pseudo, code et compagnon, jamais les sorties Strava.
- Tables : `kilomorph_players`, `kilomorph_friends`, `kilomorph_signups` (10 inscriptions par
  adresse IP et par heure au plus ; empreinte de l'IP seulement).
- Changer un pseudo injurieux (phpMyAdmin) :
  `UPDATE kilomorph_players SET pseudo = 'Coureur', pseudo_lc = 'coureur' WHERE pseudo_lc = '...' AND tag = '....';`
