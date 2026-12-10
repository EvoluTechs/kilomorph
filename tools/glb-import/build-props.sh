#!/bin/sh
# Régénère tools/companion-render/props.js à partir des GLB de décor des biomes.
# Sources (non versionnées) : /mnt/project-files/deco/<biome>/ (voir SOURCES-pixabay.md).
D=${DECO:-/mnt/project-files/deco}
# Stylized Nature MegaKit (Quaternius, CC0), converti en GLB par gltf2glb.py (préfixe nk_).
M=$D/megakit
# Ultimate Stylized Nature (Quaternius, CC0), dossier glTF converti par gltf2glb.py (préfixe us_).
U=$D/ultimate
cd "$(dirname "$0")"
python3 deco.py ../companion-render/props.js \
  arbre_orange=$D/prairie/araxhs-low-poly-6022.glb:700 arbre_rose=$D/prairie/araxhs-low-poly-5992.glb:700 \
  arbre_mauve=$D/prairie/araxhs-low-poly-6037.glb:700 moulin=$D/prairie/quaternius-windmill-1426.glb:2500 \
  cabane=$D/prairie/pixellabs-wooden-cabin-5032.glb:3000 \
  sapin_brume1=$D/brumes/quaternius-pine-tree-1228.glb:500 sapin_brume2=$D/brumes/quaternius-pine-tree-1231.glb:450 \
  sapin_brume3=$D/brumes/quaternius-pine-tree-1232.glb:450 roc_mousse1=$D/brumes/quaternius-mossy-rock-1303.glb:70 \
  roc_mousse2=$D/brumes/quaternius-mossy-rock-1304.glb:78 roc_mousse3=$D/brumes/quaternius-mossy-rock-1308.glb:116 \
  champi1=$D/brumes/quaternius-mushroom-fungi-1177.glb:160 champi2=$D/brumes/quaternius-mushroom-fungi-1179.glb:260 \
  souche=$D/brumes/quaternius-tree-stump-1444.glb:150 \
  saule1=$D/lacs/quaternius-willow-tree-1481.glb:500 saule2=$D/lacs/quaternius-willow-tree-1483.glb:550 \
  barque=$D/lacs/quaternius-boat-wooden-724.glb:172 barque_voile=$D/lacs/quaternius-boat-with-725.glb:400 \
  ponton=$D/lacs/quaternius-long-dock-911.glb:900 nenuphar=$D/lacs/quaternius-lilypad-plant-1147.glb:160 \
  roseau=$D/lacs/quaternius-grass-plant-1072.glb:100 \
  arbre_auto1=$D/automne/quaternius-common-tree-840.glb:600 arbre_auto2=$D/automne/quaternius-common-tree-841.glb:600 \
  arbre_auto3=$D/automne/quaternius-common-tree-843.glb:500 sapin_auto1=$D/automne/quaternius-pine-tree-1235.glb:550 \
  sapin_auto2=$D/automne/quaternius-pine-tree-1236.glb:450 meule=$D/automne/quaternius-hay-farm-1077.glb:300 \
  citrouille_deco=$D/automne/quaternius-pumpkin-orange-1272.glb:250 \
  colonne1=$D/desert/quaternius-broken-column-827.glb:140 colonne2=$D/desert/quaternius-broken-column-828.glb:172 \
  cactus_fleur=$D/desert/quaternius-cactus-flower-777.glb:450 cactus_rond=$D/desert/quaternius-cactus-harvested-774.glb:400 \
  cactus1=$D/desert/quaternius-cactus-plant-769.glb:300 cactus2=$D/desert/quaternius-cactus-plant-770.glb:200 \
  palmier1=$D/desert/quaternius-palm-tree-1203.glb:550 palmier2=$D/desert/quaternius-palm-tree-1204.glb:450 \
  palmier3=$D/desert/quaternius-palm-tree-1205.glb:450 \
  arche_rouge=$D/canyon/quaternius-environment-arch-949.glb:148:rouge \
  bambou1=$D/jungle/quaternius-bamboo-plant-660.glb:82 bambou2=$D/jungle/quaternius-bamboo-plant-661.glb:200 \
  buisson_j1=$D/jungle/quaternius-bush-plant-755.glb:250 buisson_j2=$D/jungle/quaternius-bush-plant-756.glb:220 \
  palmier_j=$D/jungle/quaternius-palm-tree-1206.glb:600 \
  igloo=$D/toundra/pixabay-igloo-snow-4530.glb:1500 bonhomme=$D/toundra/pixabay-snowman-winter-4528.glb:900 \
  sapin_neige1=$D/toundra/quaternius-pine-tree-1238.glb:500 sapin_neige2=$D/toundra/quaternius-pine-tree-1240.glb:550 \
  sapin_neige3=$D/toundra/quaternius-pine-tree-1241.glb:450 roc_neige1=$D/toundra/quaternius-snowy-rock-1311.glb:118 \
  roc_neige2=$D/toundra/quaternius-snowy-rock-1312.glb:96 roc_neige3=$D/toundra/quaternius-snowy-rock-1315.glb:184 \
  souche_neige=$D/toundra/quaternius-tree-stump-1445.glb:160 \
  arbre_brule1=$D/feu/quaternius-common-tree-845.glb:450:noir arbre_brule2=$D/feu/quaternius-common-tree-846.glb:450:noir \
  arbre_brule3=$D/feu/quaternius-common-tree-847.glb:350:noir \
  portail1=$D/cimes/quaternius-entrance-archway-947.glb:104 portail2=$D/cimes/quaternius-entrance-archway-948.glb:300 \
  buisson_neige1=$D/commun/quaternius-bush-snow-757.glb:350 buisson_neige2=$D/commun/quaternius-bush-snow-758.glb:250 \
  herbe1=$D/commun/quaternius-grass-plant-1067.glb:64 herbe2=$D/commun/quaternius-grass-plant-1068.glb:64 \
  fleur=$D/commun/quaternius-flower-plant-1014.glb:80 \
  rondin1=$D/commun/quaternius-wood-log-1520.glb:250 rondin2=$D/commun/quaternius-wood-log-1521.glb:200 \
  nk_arbre1=$M/CommonTree_1.glb:360 nk_arbre2=$M/CommonTree_2.glb:360 nk_arbre3=$M/CommonTree_3.glb:340 \
  nk_arbre4=$M/CommonTree_4.glb:340 nk_arbre5_auto=$M/CommonTree_5.glb:340:f=E0782E \
  nk_pin1=$M/Pine_1.glb:380 nk_pin2=$M/Pine_2.glb:380 nk_pin3=$M/Pine_3.glb:380 nk_pin4=$M/Pine_4.glb:360 \
  nk_pin5=$M/Pine_5.glb:320 nk_tordu2=$M/TwistedTree_2.glb:420 nk_tordu3=$M/TwistedTree_3.glb:420 \
  nk_tordu_vert=$M/TwistedTree_1.glb:420:f=3E8E3A nk_mort1=$M/DeadTree_1.glb:260 nk_mort2=$M/DeadTree_2.glb:260 \
  nk_mort3=$M/DeadTree_3.glb:260 nk_mort_noir4=$M/DeadTree_4.glb:260:noir nk_mort_noir5=$M/DeadTree_5.glb:260:noir \
  nk_buisson=$M/Bush_Common.glb:130:f=5E9E46 nk_buisson_rouge=$M/Bush_Common.glb:130 nk_buisson_fleurs=$M/Bush_Common_Flowers.glb:160 \
  nk_fleurs3=$M/Flower_3_Group.glb:130 nk_fleurs4=$M/Flower_4_Group.glb:170 nk_fougere=$M/Fern_1.glb:110 \
  nk_plante1=$M/Plant_1_Big.glb:90 nk_trefle=$M/Clover_2.glb:80 \
  nk_champi=$M/Mushroom_Common.glb:110 nk_polypore=$M/Mushroom_Laetiporus.glb:130 \
  nk_roc1=$M/Rock_Medium_1.glb:90 nk_roc2=$M/Rock_Medium_2.glb:80 nk_roc3=$M/Rock_Medium_3.glb:90 \
  nk_roc_rouge1=$M/Rock_Medium_1.glb:90:rouge nk_roc_rouge3=$M/Rock_Medium_3.glb:90:rouge \
  us_bouleau_or1=$U/BirchTree_1.glb:330 us_bouleau_or3=$U/BirchTree_3.glb:340 \
  us_bouleau_vert2=$U/BirchTree_2.glb:360:f=7DB457 us_bouleau_vert5=$U/BirchTree_5.glb:330:f=6FA84E \
  us_bouleau_givre=$U/BirchTree_4.glb:300:f=CFE8F6 us_erable1=$U/MapleTree_1.glb:300 us_erable2=$U/MapleTree_2.glb:320 \
  us_erable5=$U/MapleTree_5.glb:310 us_mort1=$U/DeadTree_1.glb:260 us_mort3=$U/DeadTree_3.glb:260 us_mort2=$U/DeadTree_2.glb:260 \
  us_mort8=$U/DeadTree_8.glb:260 us_mort_noir5=$U/DeadTree_5.glb:240:noir us_mort_noir9=$U/DeadTree_9.glb:240:noir \
  us_mort_sec9=$U/DeadTree_9.glb:200 us_buisson=$U/Bush.glb:90 us_buisson_fleurs=$U/Bush_Flowers.glb:110 \
  us_buisson_large=$U/Bush_Large_Flowers.glb:120 us_buisson_large_vert=$U/Bush_Large.glb:90 \
  us_buisson_sombre=$U/Bush_Small.glb:90:f=3F7A4A us_fleurs2=$U/Flower_2_Clump.glb:110 us_fleurs4=$U/Flower_4_Clump.glb:110 \
  us_fleurs5=$U/Flower_5_Clump.glb:110 us_fleurs3=$U/Flower_3_Clump.glb:110 us_herbe_large=$U/Grass_Large_Extruded.glb:84
