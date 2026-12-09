// Paysages de la balade Kilomorph : un par biome du Grand Voyage (10 000 km).
// Chemin de terre, relief, eau (lac, lave, glace), végétation, rochers, montagnes au loin,
// bornes des km et arche d'arrivée. Procédural et déterministe (même résultat à chaque export).
// Les biomes et leurs bornes en km sont aussi décrits dans l'app (data/Journey.kt).
//
// Continuité : chaque biome est un chemin sans fin, découpé en TRAIL_STAGES étapes de 10 km
// (STAGE_LZ unités le long de -z). Relief, chemin et lacs sont calculés en coordonnées globales
// et sont périodiques (période TRAIL_STAGES × STAGE_LZ) : la fin d'une étape se raccorde au début
// de la suivante, et la dernière au début de la première. L'app affiche les étapes qui entourent
// la course (une course reprend là où la précédente s'est arrêtée), le décor lointain (montagnes)
// suit la caméra, et les bornes km et l'arche sont placées selon la vraie position.
var TRAIL_STAGES = 4, STAGE_LZ = 132, STAGE_KM = 10;

// Hauteur (min, max) des décors GLB de props.js quand ils sont semés (arbres, plantes, rochers…).
var PROP_H = {
  arbre_orange: [2.6, 3.6], arbre_rose: [2.6, 3.6], arbre_mauve: [2.6, 3.6],
  sapin_brume1: [3.2, 4.6], sapin_brume2: [3.4, 4.8], sapin_brume3: [3.0, 4.2],
  roc_mousse1: [0.6, 1.1], roc_mousse2: [0.5, 0.9], roc_mousse3: [0.6, 1.1],
  champi1: [0.35, 0.6], champi2: [0.35, 0.55], souche: [0.45, 0.65],
  saule1: [3.0, 4.0], saule2: [3.0, 4.0], roseau: [0.7, 1.0], nenuphar: [0.08, 0.12],
  arbre_auto1: [3.0, 4.0], arbre_auto2: [3.2, 4.2], arbre_auto3: [3.0, 3.8], sapin_auto1: [3.4, 4.4], sapin_auto2: [3.4, 4.6],
  meule: [1.4, 1.8], citrouille_deco: [0.4, 0.6],
  cactus_fleur: [1.8, 2.4], cactus_rond: [0.8, 1.1], cactus1: [1.6, 2.2], cactus2: [0.7, 1.0],
  palmier1: [3.6, 4.6], palmier2: [3.0, 3.8], palmier3: [2.8, 3.6], colonne1: [0.9, 1.3], colonne2: [2.0, 2.8],
  bambou1: [0.8, 1.1], bambou2: [2.6, 3.6], buisson_j1: [1.0, 1.5], buisson_j2: [1.0, 1.4], palmier_j: [3.6, 4.6],
  sapin_neige1: [3.2, 4.4], sapin_neige2: [3.4, 4.6], sapin_neige3: [3.4, 4.6],
  roc_neige1: [0.6, 1.1], roc_neige2: [0.5, 0.9], roc_neige3: [0.6, 1.0], souche_neige: [0.45, 0.65],
  arbre_brule1: [2.8, 3.8], arbre_brule2: [2.8, 3.8], arbre_brule3: [3.0, 4.0],
  buisson_neige1: [1.0, 1.3], buisson_neige2: [0.9, 1.2], herbe1: [0.3, 0.45], herbe2: [0.4, 0.6], fleur: [0.2, 0.3],
  rondin1: [0.45, 0.6], rondin2: [0.45, 0.6],
  // Stylized Nature MegaKit (Quaternius, CC0) : préfixe nk_.
  nk_arbre1: [3.0, 4.0], nk_arbre2: [3.0, 4.0], nk_arbre3: [3.2, 4.2], nk_arbre4: [3.2, 4.2], nk_arbre5_auto: [3.0, 4.0],
  nk_pin1: [3.6, 5.0], nk_pin2: [3.6, 5.0], nk_pin3: [3.8, 5.2], nk_pin4: [3.6, 4.8], nk_pin5: [3.0, 4.2],
  nk_tordu2: [3.0, 4.0], nk_tordu3: [3.0, 4.0], nk_tordu_vert: [3.2, 4.2],
  nk_mort1: [2.6, 3.6], nk_mort2: [2.6, 3.6], nk_mort3: [2.8, 3.8], nk_mort_noir4: [3.0, 4.0], nk_mort_noir5: [3.0, 4.0],
  nk_buisson: [0.9, 1.3], nk_buisson_rouge: [0.9, 1.3], nk_buisson_fleurs: [0.9, 1.2], nk_fleurs3: [0.45, 0.65], nk_fleurs4: [0.4, 0.6],
  nk_fougere: [0.45, 0.7], nk_plante1: [0.6, 0.9], nk_trefle: [0.2, 0.3],
  nk_champi: [0.3, 0.5], nk_polypore: [0.3, 0.45],
  // Ultimate Stylized Nature (Quaternius, CC0) : préfixe us_.
  us_bouleau_or1: [3.2, 4.4], us_bouleau_or3: [3.2, 4.4], us_bouleau_vert2: [3.4, 4.6], us_bouleau_vert5: [3.2, 4.4], us_bouleau_givre: [3.0, 4.2],
  us_erable1: [3.0, 4.0], us_erable2: [3.0, 4.0], us_erable5: [3.2, 4.2],
  us_mort1: [2.6, 3.6], us_mort2: [2.8, 3.8], us_mort3: [2.6, 3.6], us_mort8: [2.8, 3.8], us_mort_noir5: [2.4, 3.2], us_mort_noir9: [1.4, 2.0], us_mort_sec9: [1.2, 1.8],
  us_buisson: [0.8, 1.1], us_buisson_fleurs: [0.8, 1.1], us_buisson_large: [0.9, 1.2], us_buisson_large_vert: [0.9, 1.2], us_buisson_sombre: [0.7, 1.0],
  us_fleurs2: [0.35, 0.5], us_fleurs3: [0.35, 0.5], us_fleurs4: [0.35, 0.5], us_fleurs5: [0.35, 0.5], us_herbe_large: [0.45, 0.65],
  nk_roc1: [0.7, 1.2], nk_roc2: [0.6, 1.0], nk_roc3: [0.7, 1.2], nk_roc_rouge1: [0.8, 1.4], nk_roc_rouge3: [0.8, 1.4],
};
var TRAIL_BIOMES = {
  prairie: {
    seed: 7, grass: [0x6FA84E, 0x5E9A45, 0x7DB457, 0x669F49], dry: 0x93A95A, rock: 0x8C8F88, mud: 0x8F8A5A,
    pathCol: 0xD9BC8A, relief: 0.9, walls: 6, water: 'lake', waterCol: 0x4E9FC4, lakes: [[-21, -58, 11]],
    trees: [['conifer', 0.14], ['round', 0.1], ['glb:arbre_rose', 0.11], ['glb:arbre_orange', 0.11], ['glb:arbre_mauve', 0.11], ['glb:nk_arbre1', 0.13], ['glb:nk_arbre3', 0.13],
      ['glb:us_bouleau_vert2', 0.09], ['glb:us_bouleau_vert5', 0.08]],
    treeCount: 230, rocks: 60, rockCols: [0x9A9C94, 0x7E817A], rockProps: ['nk_roc1', 'nk_roc3'],
    flowers: [0xF49AC1, 0xFFE27A, 0xFFFFFF, 0xC7A6FF], flowerCount: 220,
    mountains: 'snowy', mountCols: [0x6E7F8E, 0x7D8B98], cap: 0xF2F6FA,
    // Décors GLB (props.js) le long du chemin : avancement (0-1), côté, écart au chemin, hauteur, rotation en plus.
    landmarks: [
      { prop: 'cabane', at: 0.22, side: 1, off: 6.5, h: 4.6, turn: 0 },
      { prop: 'moulin', at: 0.55, side: 1, off: 12, h: 9.5, turn: 0.6 },
      { prop: 'cabane', at: 0.86, side: -1, off: 9, h: 4.2, turn: 0.4 },
    ],
    fences: [[0.16, 0.28, 1], [0.48, 0.6, -1]], hay: [[0.5, 1, 7.5], [0.6, 1, 8.5], [0.64, 1, 6.5]], benches: [[0.4, 1]],
    signs: [0.08, 0.7], wood: 0x8A6A48,
    scatter: [['glb:herbe1', 30, 2, 30], ['glb:herbe2', 25, 2, 30], ['glb:fleur', 15, 1.6, 12], ['glb:rondin1', 3, 4, 20],
      ['glb:nk_fleurs3', 10, 1.6, 12], ['glb:nk_fleurs4', 4, 1.8, 14], ['glb:nk_buisson_fleurs', 6, 3, 20],
      ['glb:us_fleurs4', 8, 1.6, 12], ['glb:us_fleurs5', 8, 1.6, 12], ['glb:us_buisson_large', 5, 3, 20]],
  },
  brumes: {
    seed: 11, grass: [0x3F7A4A, 0x37703F, 0x467F4E, 0x3A7445], dry: 0x6E7D52, rock: 0x6F756F, mud: 0x5E5A44,
    pathCol: 0xB59C74, relief: 1.1, walls: 7, water: 'lake', waterCol: 0x4D7F8F, lakes: [[24, -96, 7]],
    trees: [['tallpine', 0.26], ['glb:sapin_brume1', 0.12], ['glb:sapin_brume2', 0.1], ['glb:sapin_brume3', 0.1], ['glb:nk_pin1', 0.12], ['glb:nk_pin2', 0.1], ['glb:nk_pin3', 0.08], ['glb:nk_mort3', 0.02], ['glb:us_mort1', 0.03], ['mushroom', 0.05], ['conifer', 0.01]],
    treeCount: 280, rocks: 70, rockCols: [0x7B8079, 0x5F655E], rockProps: ['roc_mousse1', 'roc_mousse2', 'roc_mousse3', 'nk_roc2'],
    flowers: [0xB8F2E6, 0xE7D7FF, 0xFFFFFF], flowerCount: 120, glowFlowers: 0.5,
    mountains: 'snowy', mountCols: [0x55656F, 0x5E6E78], cap: 0xDDE6EC,
    scatter: [['glb:champi1', 30, 1.5, 10], ['glb:champi2', 12, 2, 18], ['glb:souche', 8, 3, 25], ['glb:rondin1', 4, 3, 20], ['glb:rondin2', 4, 3, 20], ['glb:herbe2', 20, 2, 25],
      ['glb:nk_fougere', 22, 2, 20], ['glb:nk_polypore', 10, 2, 16], ['glb:us_buisson_sombre', 8, 3, 20]],
    pathProps: [['lanterne', 0.16, 1.9]],
  },
  lacs: {
    seed: 23, grass: [0x74B05A, 0x68A650, 0x80BA60, 0x6CAA52], dry: 0x9DB466, rock: 0x93978F, mud: 0x8C9A6A,
    pathCol: 0xE2CC9C, relief: 0.6, walls: 4, water: 'lake', waterCol: 0x3FA7D6,
    lakes: [[-20, -30, 9], [22, -70, 10], [-24, -105, 12], [18, 0, 6]],
    trees: [['round', 0.12], ['birch', 0.08], ['glb:saule1', 0.16], ['glb:saule2', 0.16], ['glb:nk_arbre2', 0.12], ['glb:nk_arbre4', 0.11], ['conifer', 0.05],
      ['glb:us_bouleau_vert2', 0.1], ['glb:us_bouleau_vert5', 0.1]], treeCount: 190, rocks: 45, rockCols: [0xA4A79F, 0x8C9089],
    flowers: [0xFFFFFF, 0xFFE27A, 0x9FD3FF], flowerCount: 200, reeds: true, reedProp: 'roseau',
    lakeProps: { lily: 9, boats: ['barque', 'barque', 'barque_voile'], dock: 'ponton' },
    scatter: [['glb:herbe1', 25, 2, 30], ['glb:herbe2', 20, 2, 30], ['glb:fleur', 20, 1.6, 12], ['glb:nk_buisson', 7, 3, 20], ['glb:nk_trefle', 14, 1.6, 14], ['glb:us_buisson_large_vert', 5, 3, 20], ['glb:us_fleurs3', 8, 1.6, 12]],
    mountains: 'snowy', mountCols: [0x7088A0, 0x8094AA], cap: 0xFFFFFF,
  },
  automne: {
    seed: 31, grass: [0xA9A04E, 0x9C9446, 0xB3A855, 0xA39A4B], dry: 0xB39A62, rock: 0x8E8679, mud: 0x8A7650,
    pathCol: 0xD8B07A, relief: 1.4, walls: 7, water: 'lake', waterCol: 0x4F92B0, lakes: [[23, -44, 8]],
    trees: [['autumn', 0.2], ['glb:arbre_auto1', 0.09], ['glb:arbre_auto2', 0.08], ['glb:arbre_auto3', 0.06], ['glb:sapin_auto1', 0.06], ['glb:sapin_auto2', 0.05],
      ['glb:nk_tordu2', 0.07], ['glb:nk_tordu3', 0.06], ['glb:nk_arbre5_auto', 0.06],
      ['glb:us_erable1', 0.06], ['glb:us_erable2', 0.05], ['glb:us_erable5', 0.05], ['glb:us_bouleau_or1', 0.06], ['glb:us_bouleau_or3', 0.05]],
    treeCount: 270, rocks: 50, rockCols: [0x948C80, 0x7C7468],
    flowers: [0xE0532E, 0xF2A33A, 0xC9302C], flowerCount: 260, leafFlowers: true,
    mountains: 'plain', mountCols: [0x7A6E7E, 0x857A88], cap: 0xEFE6EA,
    landmarks: [
      { prop: 'meule', at: 0.3, side: 1, off: 7, h: 1.7 }, { prop: 'meule', at: 0.62, side: -1, off: 8, h: 1.6 },
      { prop: 'meule', at: 0.45, side: -1, off: 9, h: 1.8 }, { prop: 'meule', at: 0.8, side: 1, off: 6.5, h: 1.6 },
    ],
    hay: [[0.32, 1, 5], [0.36, 1, 6.5], [0.6, -1, 5.5], [0.66, -1, 7]], fences: [[0.2, 0.34, 1], [0.55, 0.7, -1]], benches: [[0.5, 1]],
    scatter: [['glb:citrouille_deco', 14, 1.8, 8], ['glb:rondin1', 4, 3, 20], ['glb:rondin2', 4, 3, 20], ['glb:souche', 5, 3, 25], ['glb:nk_buisson_rouge', 10, 3, 20], ['glb:us_fleurs2', 8, 1.6, 12]],
    wood: 0x7A5A3E,
  },
  desert: {
    seed: 41, grass: [0xE3C27E, 0xDDB975, 0xE8C989, 0xD9B46E], dry: 0xEBCF94, rock: 0xB98C5E, mud: 0x7FA650,
    pathCol: 0xC99A5E, relief: 1.6, dunes: true, walls: 4, water: 'lake', waterCol: 0x3AB0C2, lakes: [[-19, -74, 7]], oasis: true,
    trees: [['cactus', 0.3], ['glb:cactus1', 0.2], ['glb:cactus2', 0.15], ['glb:cactus_fleur', 0.15], ['glb:cactus_rond', 0.1], ['bush', 0.04], ['glb:us_mort_sec9', 0.06]],
    treeCount: 140, rocks: 40, rockCols: [0xC49A6C, 0xA97D52], oasisTrees: ['glb:palmier1', 'glb:palmier2', 'glb:palmier3'],
    flowers: [0xF2C14E, 0xE76F51], flowerCount: 50,
    landmarks: [
      { prop: 'colonne2', at: 0.25, side: 1, off: 7, h: 2.6 }, { prop: 'p:tente', at: 0.5, side: -1, off: 8, h: 1.2, r: 3 },
      { prop: 'colonne1', at: 0.28, side: 1, off: 9.5, h: 1.1, turn: 1.2 }, { prop: 'p:tente', at: 0.78, side: 1, off: 9, h: 1.1, r: 3 },
      { prop: 'colonne2', at: 0.65, side: -1, off: 10, h: 2.2 }, { prop: 'colonne1', at: 0.4, side: 1, off: 6, h: 1.0, turn: 0.4 },
    ],
    mountains: 'mesa', mountCols: [0xC97B4E, 0xB86B42], cap: 0xD99A66,
  },
  canyon: {
    seed: 53, grass: [0xC0663F, 0xB45C38, 0xC97048, 0xAD5634], dry: 0xD08A5A, rock: 0x9E4E2E, mud: 0x8E5A3C,
    pathCol: 0xE3B07E, relief: 0.8, walls: 16, wallSharp: true, water: 'river', waterCol: 0x3F9CB8, lakes: [],
    trees: [['cactus', 0.3], ['glb:cactus1', 0.15], ['bush', 0.3], ['dead', 0.07], ['glb:nk_mort1', 0.08], ['p:cheminee', 0.1]], treeCount: 110, rocks: 110, rockCols: [0xA8573A, 0x8C4630, 0xC06A44],
    rockProps: ['nk_roc_rouge1', 'nk_roc_rouge3'],
    flowers: [0xF4D35E], flowerCount: 30,
    // L'arche rouge enjambe le chemin (écart 0, tournée en travers).
    landmarks: [{ prop: 'arche_rouge', at: 0.45, side: 1, off: 0, h: 10, turn: 1.5708 }, { prop: 'arche_rouge', at: 0.7, side: 1, off: 0, h: 9.5, turn: 1.5708 }],
    bridges: [0.3, 0.8],
    mountains: 'mesa', mountCols: [0xB5583A, 0xA24C32], cap: 0xCF7A50,
  },
  jungle: {
    seed: 67, grass: [0x2F8A3E, 0x27803A, 0x379445, 0x2A8540], dry: 0x5E8A3E, rock: 0x6C7A62, mud: 0x5D6B3A,
    pathCol: 0x9C7A4E, relief: 1.2, walls: 8, water: 'lake', waterCol: 0x2E9C8E, lakes: [[22, -62, 9]],
    trees: [['palm', 0.13], ['glb:palmier_j', 0.17], ['jungle', 0.27], ['glb:bambou2', 0.1], ['glb:buisson_j1', 0.07], ['glb:buisson_j2', 0.05], ['fern', 0.03], ['glb:nk_tordu_vert', 0.1], ['glb:nk_plante1', 0.08]],
    treeCount: 290, rocks: 40, rockCols: [0x6E7D66, 0x58664F],
    flowers: [0xFF4F79, 0xFFB627, 0xB86BFF, 0xFF7A3D], flowerCount: 260,
    landmarks: [{ prop: 'p:temple', at: 0.55, side: 1, off: 15, h: 1.1, r: 7 }, { prop: 'p:temple', at: 0.35, side: -1, off: 17, h: 0.9, r: 6 }],
    scatter: [['glb:bambou1', 25, 1.8, 12], ['glb:herbe2', 25, 2, 25], ['fern', 10, 2, 10], ['glb:nk_fougere', 18, 2, 16], ['glb:us_buisson_large_vert', 6, 3, 20], ['glb:us_herbe_large', 10, 2, 18]],
    mountains: 'plain', mountCols: [0x3E6E52, 0x4A7A5C], cap: 0x5E8E6A,
  },
  toundra: {
    seed: 79, grass: [0xEEF3F7, 0xE2EAF0, 0xF6F9FB, 0xDCE6EE], dry: 0xC9D2D8, rock: 0x8D98A3, mud: 0xA9C2D2,
    pathCol: 0xB8AFA3, relief: 1.0, walls: 7, water: 'ice', waterCol: 0x9ED6EC, lakes: [[-21, -58, 11], [20, -110, 8]],
    trees: [['snowpine', 0.35], ['glb:sapin_neige1', 0.2], ['glb:sapin_neige2', 0.15], ['glb:sapin_neige3', 0.13], ['glb:buisson_neige1', 0.07], ['glb:buisson_neige2', 0.05], ['glb:nk_mort2', 0.03], ['glb:us_mort8', 0.02]],
    treeCount: 220, rocks: 70, rockCols: [0x9AA6B2, 0x7F8B97], rockProps: ['roc_neige1', 'roc_neige2', 'roc_neige3'],
    flowers: [], flowerCount: 0,
    landmarks: [
      { prop: 'igloo', at: 0.4, side: 1, off: 8, h: 2.1 }, { prop: 'bonhomme', at: 0.62, side: -1, off: 3.2, h: 1.5, turn: 0.3 },
      { prop: 'igloo', at: 0.75, side: -1, off: 9, h: 2.3 }, { prop: 'bonhomme', at: 0.3, side: 1, off: 3.4, h: 1.4, turn: -0.3 },
    ],
    scatter: [['glb:souche_neige', 5, 3, 25], ['p:glace', 12, 3, 22]],
    mountains: 'snowy', mountCols: [0x9AAAB8, 0xA8B6C2], cap: 0xFFFFFF, bigMountains: 1.3,
  },
  volcan: {
    seed: 89, grass: [0x3A3433, 0x433B39, 0x332E2D, 0x4A403C], dry: 0x5A4A42, rock: 0x2A2625, mud: 0x6B2A1A,
    pathCol: 0x7D6A5C, relief: 1.3, walls: 8, water: 'lava', waterCol: 0xFF5A1F, lakes: [[-21, -58, 10], [22, -100, 7]],
    trees: [['dead', 0.13], ['glb:arbre_brule1', 0.16], ['glb:arbre_brule2', 0.14], ['glb:arbre_brule3', 0.1], ['glb:nk_mort_noir4', 0.08], ['glb:nk_mort_noir5', 0.08], ['glb:us_mort_noir5', 0.04], ['crystal', 0.27]],
    treeCount: 130, crystalCols: [0xFF3B2E, 0xFF7A2E, 0xC81E3A, 0xFFB03A], rocks: 110, rockCols: [0x2E2A29, 0x3B3533],
    flowers: [0xFF6A1F, 0xFFA02E], flowerCount: 160, glowFlowers: 1.2,
    scatter: [['p:roche_lave', 22, 2.2, 25], ['p:geyser', 3, 7, 22]],
    mountains: 'volcano', mountCols: [0x2E2828, 0x3A3232], cap: 0xFF5A1F,
  },
  cimes: {
    seed: 97, grass: [0x7FA88E, 0x739E84, 0x8AB298, 0x6E967E], dry: 0xA9B7A6, rock: 0x9AA2B0, mud: 0x8FA3B5,
    pathCol: 0xE9E2D2, relief: 1.2, walls: 9, water: 'lake', waterCol: 0x7FC8F0, lakes: [[-22, -80, 8]],
    trees: [['crystal', 0.42], ['conifer', 0.22], ['glb:nk_pin4', 0.12], ['glb:nk_pin5', 0.12], ['glb:us_bouleau_givre', 0.12]], treeCount: 170, crystalCols: [0x8FE3FF, 0xC9A6FF, 0xFFFFFF], rocks: 80, rockCols: [0xB3BAC6, 0x98A0AE],
    rockProps: ['nk_roc2'],
    flowers: [0xFFFFFF, 0xC9A6FF, 0x8FE3FF], flowerCount: 160, glowFlowers: 0.6,
    // Portails de pierre en travers du chemin.
    landmarks: [{ prop: 'portail2', at: 0.3, side: 1, off: 0, h: 5 }, { prop: 'portail1', at: 0.6, side: 1, off: 0, h: 4.6 }, { prop: 'portail2', at: 0.75, side: 1, off: 0, h: 5.2 }],
    scatter: [['p:nuage', 14, 3, 16], ['p:ile', 5, 12, 30], ['glb:herbe1', 25, 2, 25]],
    mountains: 'snowy', mountCols: [0x8A96AA, 0x98A3B6], cap: 0xFFFFFF, bigMountains: 1.6, floating: true,
  },
};

function trailWorld(B) {
  var K = TRAIL_STAGES, LZ = STAGE_LZ, P = K * LZ;
  // Fréquence arrondie pour que la fonction soit périodique sur P.
  function fq(f) { return 2 * Math.PI * Math.max(1, Math.round(f * P / (2 * Math.PI))) / P; }
  function smooth(a, b, x) { var t = Math.max(0, Math.min(1, (x - a) / (b - a))); return t * t * (3 - 2 * t); }
  var f045 = fq(0.045), f12 = fq(0.12), f11 = fq(0.11), f23 = fq(0.23), f05 = fq(0.05), f13 = fq(0.13), f37 = fq(0.37), f2 = fq(0.2);
  function pathX(z) { return 6 * Math.sin(z * f045) + 2.5 * Math.sin(z * f12 + 1); }
  // Lacs d'une étape (index global, même négatif) : ceux du biome, déplacés selon l'étape
  // et toujours écartés du chemin.
  function stageLakes(si) {
    var c = ((si % K) + K) % K;
    return B.lakes.map(function (l) {
      var r = l[2];
      var zl = -(((10 - l[1]) * LZ / 138 + c * 41) % LZ);
      zl = Math.min(-0.9 * r, Math.max(-LZ + 0.9 * r, zl));
      var z = zl - si * LZ, x = (c % 2) ? -l[0] : l[0];
      var need = r * 1.25 + 2.6, lo = Infinity, hi = -Infinity;
      for (var zz = z - r * 1.7; zz <= z + r * 1.7; zz += 0.5) { var px = pathX(zz); lo = Math.min(lo, px); hi = Math.max(hi, px); }
      var side = x >= (lo + hi) / 2 ? 1 : -1;
      if (side > 0) x = Math.max(x, hi + need); else x = Math.min(x, lo - need);
      if (Math.abs(x) > 40) x = side > 0 ? lo - need : hi + need;
      return { x: x, z: z, r: r };
    });
  }
  return { K: K, LZ: LZ, P: P, fq: fq, smooth: smooth, pathX: pathX, stageLakes: stageLakes,
    f: { f11: f11, f23: f23, f05: f05, f13: f13, f37: f37, f2: f2 } };
}

function buildTrail(T, biomeId, stage) {
  var B = TRAIL_BIOMES[biomeId || 'prairie'];
  stage = stage || 0;
  var W = trailWorld(B), LZ = W.LZ, F = W.f;
  // Bande de l'étape, en z global : de zA (début) à zB (fin), zA > zB.
  var zA = -stage * LZ, zB = zA - LZ;
  var seed = (B.seed * 131 + stage * 7919) % 2147483647 || 1;
  function rnd() { seed = (seed * 16807) % 2147483647; return (seed - 1) / 2147483646; }
  function pick(list) {
    var r = rnd(), acc = 0;
    for (var i = 0; i < list.length; i++) { acc += list[i][1]; if (r <= acc) return list[i][0]; }
    return list[list.length - 1][0];
  }
  var smooth = W.smooth, pathX = W.pathX;
  // Lacs de l'étape (eau dessinée ici) ; le relief tient aussi compte des lacs des étapes voisines.
  var LAKES = W.stageLakes(stage);
  var DIP = W.stageLakes(stage - 1).concat(LAKES, W.stageLakes(stage + 1));
  function base(x, z) {
    var h = 0.9 * Math.sin(x * 0.15) * Math.cos(z * F.f11) + 0.5 * Math.sin(x * 0.31 + z * F.f23);
    if (B.dunes) h = 1.4 * Math.sin(x * 0.09 + z * F.f05) + 0.6 * Math.sin(x * 0.21 - z * F.f13) + 0.3 * Math.sin(z * F.f37);
    return h * B.relief;
  }
  function lakeDip(x, z) {
    var m = 0;
    for (var i = 0; i < DIP.length; i++) {
      var L = DIP[i], dx = x - L.x, dz = (z - L.z) * 0.8;
      m = Math.max(m, Math.exp(-(dx * dx + dz * dz) / (L.r * L.r)));
    }
    return m;
  }
  // Rivière au fond du canyon : longe le chemin, d'un côté.
  function riverX(z) { return pathX(z) + 3.6 + 0.8 * Math.sin(z * F.f2); }
  function height(x, z) {
    var d = Math.abs(x - pathX(z));
    var s = B.wallSharp ? smooth(5, 13, d) : smooth(2.2, 26, d);
    var h = base(x, z) * (0.4 + 0.6 * s) + s * s * B.walls - lakeDip(x, z) * 7;
    if (B.wallSharp) h += Math.round(h / 3.2) * 0.9; // gradins du canyon
    if (B.water === 'river') { var dr = Math.abs(x - riverX(z)); h -= Math.exp(-dr * dr / 2.2) * 1.6; }
    return h;
  }
  var WATER_Y = -0.35;

  var g = new T.Group();
  var mats = {};
  function M(col, em) {
    var k = col + '_' + (em || 0);
    if (!mats[k]) mats[k] = new T.MeshStandardMaterial({ color: col, flatShading: true, roughness: 0.9, emissive: em ? col : 0, emissiveIntensity: em || 0 });
    return mats[k];
  }
  function put(geo, col, x, y, z, em) { var m = new T.Mesh(geo, M(col, em)); m.position.set(x, y, z); g.add(m); return m; }
  function C(h) { return new T.Color(h); }

  // Terrain : grille à facettes, couleur par triangle.
  (function () {
    // Pas de 2,2 : 60 rangées par étape (nombre pair), les grilles des étapes se raccordent.
    var X0 = -46, X1 = 46, Z0 = zB, S = 2.2;
    var nx = Math.round((X1 - X0) / S), nz = Math.round(LZ / S);
    var pos = [], col = [];
    var grass = B.grass.map(C);
    var dry = C(B.dry), rock = C(B.rock), mud = C(B.mud);
    function P(i, j) {
      var x = X0 + i * S + (j % 2) * S * 0.5, z = Z0 + j * S;
      return [x, height(x, z), z];
    }
    function tri(a, b, c) {
      pos.push(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2]);
      var cx = (a[0] + b[0] + c[0]) / 3, cy = (a[1] + b[1] + c[1]) / 3, cz = (a[2] + b[2] + c[2]) / 3;
      var d = Math.abs(cx - pathX(cz));
      var k;
      if (d < 2.0) k = dry;
      else if (cy < WATER_Y + 0.35 && (lakeDip(cx, cz) > 0.04 || B.water === 'river')) k = mud;
      else if (cy > (B.wallSharp ? 3.5 : 5.2)) k = (B.wallSharp && rnd() < 0.5) ? grass[Math.floor(rnd() * grass.length)] : rock;
      else k = grass[Math.floor(rnd() * grass.length)];
      for (var q = 0; q < 3; q++) col.push(k.r, k.g, k.b);
    }
    for (var j = 0; j < nz; j++) for (var i = 0; i < nx; i++) {
      var a = P(i, j), b = P(i + 1, j), c = P(i, j + 1), d2 = P(i + 1, j + 1);
      tri(a, c, b); tri(b, c, d2);
    }
    var geo = new T.BufferGeometry();
    geo.setAttribute('position', new T.Float32BufferAttribute(pos, 3));
    geo.setAttribute('color', new T.Float32BufferAttribute(col, 3));
    var mat = new T.MeshStandardMaterial({ color: 0xFFFFFF, vertexColors: true, flatShading: true, roughness: 1 });
    g.add(new T.Mesh(geo, mat));
  })();

  // Chemin : points + ruban de terre claire.
  var path = [];
  for (var pi = 0; pi <= LZ / 0.75 + 1e-6; pi++) { var z = zA - pi * 0.75; path.push(new T.Vector3(pathX(z), height(pathX(z), z), z)); }
  (function () {
    var pos = [];
    for (var i = 0; i < path.length - 1; i++) {
      var a = path[i], b = path[i + 1];
      var t = new T.Vector3().subVectors(b, a).normalize();
      var n = new T.Vector3(-t.z, 0, t.x).multiplyScalar(0.8);
      var p = [a.clone().add(n), a.clone().sub(n), b.clone().add(n), b.clone().sub(n)];
      p.forEach(function (v) { v.y += 0.1; });
      pos.push(p[0].x, p[0].y, p[0].z, p[2].x, p[2].y, p[2].z, p[1].x, p[1].y, p[1].z);
      pos.push(p[1].x, p[1].y, p[1].z, p[2].x, p[2].y, p[2].z, p[3].x, p[3].y, p[3].z);
    }
    var geo = new T.BufferGeometry();
    geo.setAttribute('position', new T.Float32BufferAttribute(pos, 3));
    g.add(new T.Mesh(geo, M(B.pathCol)));
  })();

  var lens = [0];
  for (var i = 1; i < path.length; i++) lens.push(lens[i - 1] + path[i].distanceTo(path[i - 1]));
  var total = lens[lens.length - 1];
  function idx(d) { for (var i = 1; i < lens.length; i++) if (lens[i] >= d) return i; return path.length - 1; }
  function at(d) { return path[idx(d)]; }
  // Point au bord du chemin : avancement f (0-1 de la balade), côté (+1 / -1), écart.
  // yaw : rotation qui tourne l'avant (+z) d'un objet vers le chemin.
  function beside(f, side, off) {
    var i = Math.min(path.length - 2, idx(total * f)), a = path[i], b = path[i + 1];
    var tx = b.x - a.x, tz = b.z - a.z, l = Math.hypot(tx, tz) || 1;
    tx /= l; tz /= l;
    var nx = -tz * side, nz = tx * side;
    return { x: a.x + nx * off, z: a.z + nz * off, yaw: Math.atan2(-nx, -nz), tx: tx, tz: tz, nx: nx, nz: nz, i: i };
  }
  // Décors GLB importés (TRAIL_PROPS, généré par tools/glb-import/deco.py).
  var propGeo = {};
  function prop(name, x, zz, h, yaw, sink, yAbs) {
    var P = (typeof TRAIL_PROPS !== 'undefined') && TRAIL_PROPS[name];
    if (!P) return null;
    if (!propGeo[name]) {
      var geo = new T.BufferGeometry(), col = [];
      geo.setAttribute('position', new T.Float32BufferAttribute(P.p, 3));
      P.c.forEach(function (hx) { var c = new T.Color(hx); for (var k = 0; k < 3; k++) col.push(c.r, c.g, c.b); });
      geo.setAttribute('color', new T.Float32BufferAttribute(col, 3));
      propGeo[name] = geo;
    }
    var m = new T.Mesh(propGeo[name], new T.MeshStandardMaterial({ color: 0xFFFFFF, vertexColors: true, flatShading: true, roughness: 0.9 }));
    // Posé au point le plus bas de son emprise : pas de coin qui flotte au-dessus d'une pente.
    var r = Math.max(P.w, P.d) * h * 0.45, y = height(x, zz);
    [[1, 0], [-1, 0], [0, 1], [0, -1]].forEach(function (o) { y = Math.min(y, height(x + o[0] * r, zz + o[1] * r)); });
    m.position.set(x, yAbs != null ? yAbs : y - (sink || 0.05) * h, zz);
    m.rotation.y = yaw || 0;
    m.scale.setScalar(h);
    g.add(m);
    return m;
  }
  // Décors répartis entre les étapes : l'élément n va à l'étape n % K ; une étape sans élément
  // reprend un élément en miroir (autre côté, autre avancement). mirror2 : aussi à l'étape n + 2.
  function forStage(list, mirror2, flip) {
    var K = W.K, out = [];
    (list || []).forEach(function (it, n) {
      if (n % K === stage) out.push(it);
      else if (mirror2 && (n + 2) % K === stage) out.push(flip(it));
    });
    if (!out.length && list && list.length && !mirror2) out.push(flip(list[stage % list.length]));
    return out;
  }
  var blockers = [];
  forStage(B.landmarks, false, function (L) {
    return { prop: L.prop, at: 1 - L.at, side: -L.side, off: L.off, h: L.h, r: L.r, turn: (L.turn || 0) + (L.off > 0 ? 0.8 : 0) };
  }).forEach(function (L) {
    var q = beside(L.at, L.side, L.off);
    if (lakeDip(q.x, q.z) > 0.05) q = beside(L.at, -L.side, L.off); // jamais dans un lac
    if (L.prop.indexOf('p:') === 0) {
      big(L.prop.slice(2), q.x, q.z, L.h, q.yaw + (L.turn || 0));
      if (L.off > 0) blockers.push({ x: q.x, z: q.z, r: L.r || L.h * 0.9 + 1 });
    } else if (prop(L.prop, q.x, q.z, L.h, q.yaw + (L.turn || 0), 0.03) && L.off > 0) {
      var P = TRAIL_PROPS[L.prop];
      blockers.push({ x: q.x, z: q.z, r: Math.max(P.w, P.d) * L.h * 0.75 + 1 });
    }
  });

  // Eau : lacs, lave ou glace.
  var waterEm = B.water === 'lava' ? 1.1 : B.water === 'ice' ? 0.12 : 0.18;
  LAKES.forEach(function (L) {
    var w = new T.Mesh(new T.CircleGeometry(L.r * 1.25, 18), M(B.waterCol, waterEm));
    w.rotation.x = -Math.PI / 2; w.scale.set(1, 1.25, 1); w.position.set(L.x, WATER_Y, L.z); g.add(w);
    if (B.water === 'lava') {
      // Croûte sombre flottante sur la lave.
      for (var c = 0; c < 7; c++) {
        var an = rnd() * 6.28, rr = rnd() * L.r * 0.9;
        var cr = put(new T.CylinderGeometry(0.6 + rnd() * 1.2, 0.8 + rnd() * 1.2, 0.12, 6), 0x2A2423, L.x + Math.cos(an) * rr, WATER_Y + 0.04, L.z + Math.sin(an) * rr * 1.2);
        cr.rotation.y = rnd() * 3;
      }
    }
    if (B.oasis) {
      for (var pI = 0; pI < 6; pI++) {
        var a2 = pI / 6 * 6.28 + rnd() * 0.4, px = L.x + Math.cos(a2) * L.r * 1.05, pz = L.z + Math.sin(a2) * L.r * 1.25;
        tree(B.oasisTrees ? B.oasisTrees[pI % B.oasisTrees.length] : 'palm', px, pz, 1 + rnd() * 0.3);
      }
    }
  });
  if (B.water === 'river') {
    var pos = [];
    for (var rz = zA; rz > zB + 1e-6; rz -= 1.5) {
      var x0 = riverX(rz), x1 = riverX(rz - 1.5), y = -0.55;
      pos.push(x0 - 1.1, y, rz, x0 + 1.1, y, rz, x1 - 1.1, y, rz - 1.5);
      pos.push(x0 + 1.1, y, rz, x1 + 1.1, y, rz - 1.5, x1 - 1.1, y, rz - 1.5);
    }
    var rg = new T.BufferGeometry();
    rg.setAttribute('position', new T.Float32BufferAttribute(pos, 3));
    g.add(new T.Mesh(rg, M(B.waterCol, 0.2)));
  }

  function free(x, z, minD) {
    if (Math.abs(x - pathX(z)) < minD) return false;
    if (lakeDip(x, z) > 0.12) return false;
    if (B.water === 'river' && Math.abs(x - riverX(z)) < 1.6) return false;
    for (var k = 0; k < blockers.length; k++) {
      var bl = blockers[k];
      if ((x - bl.x) * (x - bl.x) + (z - bl.z) * (z - bl.z) < bl.r * bl.r) return false;
    }
    return true;
  }

  // Végétation.
  function tree(kind, x, zz, s) {
    var y = height(x, zz);
    var trunk = 0x6B4A33;
    if (kind.indexOf('glb:') === 0) {
      var nm = kind.slice(4), hr = PROP_H[nm] || [2.6, 3.6];
      prop(nm, x, zz, (hr[0] + rnd() * (hr[1] - hr[0])) * Math.min(1.15, Math.max(0.85, s)), rnd() * 6.28, 0.04);
      return;
    }
    if (kind.indexOf('p:') === 0) { big(kind.slice(2), x, zz, s, rnd() * 6.28); return; }
    switch (kind) {
      case 'conifer': {
        var gc = rnd() < 0.5 ? 0x2E6B45 : 0x3B7D4F;
        put(new T.CylinderGeometry(0.12 * s, 0.16 * s, 0.9 * s, 5), trunk, x, y + 0.45 * s, zz);
        put(new T.ConeGeometry(0.95 * s, 1.6 * s, 7), gc, x, y + 1.5 * s, zz);
        put(new T.ConeGeometry(0.7 * s, 1.3 * s, 7), gc, x, y + 2.3 * s, zz);
        break;
      }
      case 'tallpine': {
        var tc = rnd() < 0.5 ? 0x1F4F36 : 0x285C40;
        s *= 1.3;
        put(new T.CylinderGeometry(0.1 * s, 0.15 * s, 1.4 * s, 5), 0x4E3828, x, y + 0.7 * s, zz);
        for (var k = 0; k < 4; k++) put(new T.ConeGeometry((0.95 - k * 0.2) * s, 1.2 * s, 7), tc, x, y + (1.4 + k * 0.75) * s, zz);
        break;
      }
      case 'round':
        put(new T.CylinderGeometry(0.12 * s, 0.16 * s, 0.9 * s, 5), trunk, x, y + 0.45 * s, zz);
        put(new T.IcosahedronGeometry(1.0 * s, 0), rnd() < 0.5 ? 0x5FA04A : 0x75B04F, x, y + 1.55 * s, zz);
        break;
      case 'birch':
        put(new T.CylinderGeometry(0.09 * s, 0.12 * s, 1.8 * s, 5), 0xEDEBE4, x, y + 0.9 * s, zz);
        put(new T.IcosahedronGeometry(0.75 * s, 0), rnd() < 0.5 ? 0x9CCB5A : 0x8BC04F, x, y + 2.0 * s, zz);
        break;
      case 'autumn': {
        var ac = [0xE2632C, 0xF2A33A, 0xC9402C, 0xE8C14A][Math.floor(rnd() * 4)];
        put(new T.CylinderGeometry(0.12 * s, 0.17 * s, 1.0 * s, 5), 0x5E4030, x, y + 0.5 * s, zz);
        put(new T.IcosahedronGeometry(1.05 * s, 0), ac, x, y + 1.6 * s, zz);
        if (rnd() < 0.5) put(new T.IcosahedronGeometry(0.6 * s, 0), ac, x + 0.5 * s, y + 2.2 * s, zz + 0.2 * s);
        break;
      }
      case 'mushroom': {
        var mc = rnd() < 0.5 ? 0xD8443C : 0x9C6BD8;
        put(new T.CylinderGeometry(0.16 * s, 0.22 * s, 1.0 * s, 6), 0xEFE6D2, x, y + 0.5 * s, zz);
        put(new T.SphereGeometry(0.75 * s, 7, 4, 0, Math.PI * 2, 0, Math.PI / 2), mc, x, y + 0.95 * s, zz, 0.15);
        break;
      }
      case 'cactus': {
        var cc = rnd() < 0.5 ? 0x5C8A3A : 0x6B9A45;
        var h = (1.4 + rnd() * 1.2) * s;
        put(new T.CylinderGeometry(0.22 * s, 0.25 * s, h, 7), cc, x, y + h / 2, zz);
        put(new T.SphereGeometry(0.22 * s, 7, 4), cc, x, y + h, zz);
        [-1, 1].forEach(function (sd) {
          if (rnd() < 0.7) {
            var ah = h * (0.35 + rnd() * 0.25);
            put(new T.CylinderGeometry(0.13 * s, 0.13 * s, 0.5 * s, 6), cc, x + sd * 0.38 * s, y + ah, zz).rotation.z = Math.PI / 2;
            put(new T.CylinderGeometry(0.13 * s, 0.14 * s, 0.7 * s, 6), cc, x + sd * 0.6 * s, y + ah + 0.32 * s, zz);
          }
        });
        break;
      }
      case 'bush':
        put(new T.IcosahedronGeometry(0.45 * s, 0), B.dunes ? 0x9A9A52 : 0x8A7A45, x, y + 0.3 * s, zz);
        break;
      case 'dead': {
        var dc = B.water === 'lava' ? 0x1E1A19 : B.water === 'ice' ? 0x5E5650 : 0x6E5A48;
        put(new T.CylinderGeometry(0.07 * s, 0.14 * s, 1.8 * s, 5), dc, x, y + 0.9 * s, zz);
        for (var b = 0; b < 3; b++) {
          var br = put(new T.CylinderGeometry(0.03 * s, 0.06 * s, 0.8 * s, 4), dc, x, y + (1.1 + b * 0.3) * s, zz);
          br.rotation.set((rnd() - 0.5) * 1.6, rnd() * 3, (rnd() < 0.5 ? -1 : 1) * (0.6 + rnd() * 0.5));
        }
        break;
      }
      case 'crystal': {
        var cols = B.crystalCols || [0x8FE3FF];
        var col = cols[Math.floor(rnd() * cols.length)];
        var n = 1 + Math.floor(rnd() * 3);
        for (var q = 0; q < n; q++) {
          var cs = (0.5 + rnd() * 0.6) * s;
          var cr = put(new T.OctahedronGeometry(cs, 0), col, x + (rnd() - 0.5) * 0.8 * s, y + cs * 1.2, zz + (rnd() - 0.5) * 0.8 * s, 0.6);
          cr.scale.set(0.5, 1.6, 0.5); cr.rotation.set((rnd() - 0.5) * 0.5, rnd() * 3, (rnd() - 0.5) * 0.5);
        }
        break;
      }
      case 'palm': {
        var ph = (2.4 + rnd() * 0.8) * s, lean = (rnd() - 0.5) * 0.5;
        for (var sg = 0; sg < 4; sg++) {
          var t0 = sg / 4;
          put(new T.CylinderGeometry(0.12 * s, 0.15 * s, ph / 4 + 0.05, 6), 0x8A6A48, x + lean * t0 * t0 * ph * 0.5, y + ph * (t0 + 0.125), zz);
        }
        var tx = x + lean * ph * 0.5, ty = y + ph;
        for (var lf = 0; lf < 6; lf++) {
          var la = lf / 6 * Math.PI * 2;
          var leaf = put(new T.ConeGeometry(0.28 * s, 1.7 * s, 4), rnd() < 0.5 ? 0x2F8A3E : 0x3E9A48, tx + Math.cos(la) * 0.7 * s, ty - 0.15 * s, zz + Math.sin(la) * 0.7 * s);
          leaf.rotation.set(0, -la, 0);
          leaf.rotateZ(-Math.PI / 2 - 0.45);
          leaf.scale.set(1, 1, 0.35);
        }
        break;
      }
      case 'jungle': {
        put(new T.CylinderGeometry(0.16 * s, 0.24 * s, 2.0 * s, 6), 0x5A4430, x, y + 1.0 * s, zz);
        var jc = [0x1F7A35, 0x2A8C40, 0x186B2E][Math.floor(rnd() * 3)];
        put(new T.IcosahedronGeometry(1.3 * s, 0), jc, x, y + 2.5 * s, zz);
        put(new T.IcosahedronGeometry(0.9 * s, 0), jc, x + 0.8 * s, y + 2.1 * s, zz - 0.3 * s);
        if (rnd() < 0.4) put(new T.CylinderGeometry(0.03, 0.03, 1.6 * s, 4), 0x3E7A2A, x + 0.6 * s, y + 1.4 * s, zz + 0.5 * s);
        break;
      }
      case 'fern':
        for (var f2 = 0; f2 < 5; f2++) {
          var fa = f2 / 5 * Math.PI * 2;
          var fr = put(new T.ConeGeometry(0.18 * s, 1.0 * s, 4), 0x3FA04A, x + Math.cos(fa) * 0.3 * s, y + 0.35 * s, zz + Math.sin(fa) * 0.3 * s);
          fr.rotation.set(0, -fa, 0); fr.rotateZ(-0.9); fr.scale.set(1, 1, 0.3);
        }
        break;
      case 'snowpine': {
        put(new T.CylinderGeometry(0.12 * s, 0.16 * s, 0.9 * s, 5), 0x5A4030, x, y + 0.45 * s, zz);
        put(new T.ConeGeometry(0.95 * s, 1.6 * s, 7), 0x2E5E48, x, y + 1.5 * s, zz);
        put(new T.ConeGeometry(0.72 * s, 0.6 * s, 7), 0xF4F8FB, x, y + 1.95 * s, zz);
        put(new T.ConeGeometry(0.7 * s, 1.3 * s, 7), 0x2E5E48, x, y + 2.3 * s, zz);
        put(new T.ConeGeometry(0.42 * s, 0.6 * s, 7), 0xF4F8FB, x, y + 2.75 * s, zz);
        break;
      }
    }
  }
  // Décors modélisés ici, dans le même style à facettes (pas de GLB disponible).
  function big(kind, x, zz, s, yaw) {
    var y = height(x, zz), grp = new T.Group();
    function add(geo, col, px, py, pz, em) { var m = new T.Mesh(geo, M(col, em)); m.position.set(px, py, pz); grp.add(m); return m; }
    switch (kind) {
      case 'lanterne': { // lanterne de pierre (Brumes) : socle, fût, foyer lumineux, toit
        var st = 0x8E948C, st2 = 0x7A8079;
        add(new T.CylinderGeometry(0.42, 0.48, 0.18, 6), st2, 0, 0.09, 0);
        add(new T.CylinderGeometry(0.13, 0.16, 0.75, 6), st, 0, 0.55, 0);
        add(new T.CylinderGeometry(0.34, 0.3, 0.12, 6), st2, 0, 0.98, 0);
        add(new T.BoxGeometry(0.42, 0.36, 0.42), 0xFFD27A, 0, 1.22, 0, 0.9);
        [[1, 0], [-1, 0], [0, 1], [0, -1]].forEach(function (o) { add(new T.BoxGeometry(0.08, 0.38, 0.08), st, o[0] * 0.2, 1.22, o[1] * 0.2); });
        add(new T.ConeGeometry(0.5, 0.36, 6), st, 0, 1.58, 0);
        add(new T.IcosahedronGeometry(0.08, 0), st2, 0, 1.8, 0);
        break;
      }
      case 'tente': { // tente du désert, toile rayée
        add(new T.ConeGeometry(1.5, 1.7, 4), 0xE9D8B4, 0, 0.85, 0).rotation.y = Math.PI / 4;
        add(new T.ConeGeometry(1.52, 0.35, 4), 0xC8553D, 0, 0.92, 0).rotation.y = Math.PI / 4;
        add(new T.BoxGeometry(0.6, 0.8, 0.05), 0x3A2A22, 0, 0.4, 1.02);
        add(new T.CylinderGeometry(0.04, 0.04, 2.1, 5), 0x6B4A33, 0, 1.05, 0);
        add(new T.CylinderGeometry(0.5, 0.5, 0.05, 8), 0x8C6A4A, 1.6, 0.03, 0.9);
        break;
      }
      case 'cheminee': { // cheminée de fée (Canyon) : colonne de grès à étages, chapeau sombre
        var hh = 0, rr = 0.75;
        var cols = [0xC0663F, 0xB45C38, 0xCF7A50, 0xA9542F];
        for (var k = 0; k < 4; k++) {
          var sh = 0.8 + rnd() * 0.6;
          add(new T.CylinderGeometry(rr * 0.85, rr, sh, 7), cols[k % 4], 0, hh + sh / 2, 0).rotation.y = rnd() * 3;
          hh += sh; rr *= 0.82;
        }
        add(new T.CylinderGeometry(rr * 1.9, rr * 1.4, 0.35, 7), 0x6E3A28, 0, hh + 0.17, 0);
        break;
      }
      case 'glace': { // blocs de glace (Toundra)
        var n = 2 + Math.floor(rnd() * 3);
        for (var k = 0; k < n; k++) {
          var bs = 0.4 + rnd() * 0.6;
          var b = add(new T.BoxGeometry(bs, bs * (1 + rnd()), bs * 0.8), rnd() < 0.5 ? 0xBFE8F7 : 0xA6DCF2, (rnd() - 0.5) * 1.2, bs * 0.45, (rnd() - 0.5) * 1.2, 0.12);
          b.rotation.set((rnd() - 0.5) * 0.6, rnd() * 3, (rnd() - 0.5) * 0.6);
        }
        break;
      }
      case 'roche_lave': { // rocher noir fendu de lave (Terres de Feu)
        var rs = 0.6 + rnd() * 0.6;
        add(new T.IcosahedronGeometry(rs, 0), 0x2A2423, 0, rs * 0.5, 0).rotation.set(rnd() * 3, rnd() * 3, 0);
        for (var k = 0; k < 4; k++) {
          var a = rnd() * 6.28;
          add(new T.OctahedronGeometry(rs * 0.22, 0), 0xFF6A1F, Math.cos(a) * rs * 0.78, rs * (0.2 + rnd() * 0.6), Math.sin(a) * rs * 0.78, 1.3).scale.set(1, 0.4, 1);
        }
        break;
      }
      case 'geyser': { // geyser de vapeur au cratère rougeoyant
        add(new T.CylinderGeometry(0.9, 1.6, 0.7, 7), 0x3B3533, 0, 0.35, 0);
        add(new T.CylinderGeometry(0.55, 0.55, 0.06, 7), 0xFF8A2E, 0, 0.72, 0, 1.4);
        for (var k = 0; k < 6; k++) add(new T.IcosahedronGeometry(0.4 + k * 0.17, 0), k < 2 ? 0xF2EEE8 : 0xD9D4CE, (rnd() - 0.5) * 0.3 * k, 1.1 + k * 0.75, (rnd() - 0.5) * 0.3 * k, 0.05);
        break;
      }
      case 'nuage': { // petit nuage qui flotte près du chemin (Cimes)
        var cy = 2.6 + rnd() * 2.6;
        for (var k = 0; k < 5; k++) add(new T.IcosahedronGeometry(0.5 + rnd() * 0.45, 1), 0xFFFFFF, (k - 2) * 0.55, cy + rnd() * 0.3, (rnd() - 0.5) * 0.5, 0.12).scale.set(1, 0.7, 1);
        break;
      }
      case 'ile': { // île flottante (Cimes) : roc renversé, prairie, petit arbre et cristal
        var ir = 1.6 + rnd() * 1.4, iy = 4 + rnd() * 5;
        add(new T.ConeGeometry(ir, ir * 1.7, 7), 0x8A8F9A, 0, iy - ir * 0.85, 0).rotation.x = Math.PI;
        add(new T.CylinderGeometry(ir, ir * 0.97, 0.45, 7), 0x7FA88E, 0, iy + 0.22, 0);
        add(new T.ConeGeometry(ir * 0.3, ir * 0.9, 7), 0x2E6B45, ir * 0.35, iy + 0.45 + ir * 0.45, 0);
        add(new T.OctahedronGeometry(ir * 0.18, 0), 0x8FE3FF, -ir * 0.4, iy + 0.45 + ir * 0.2, ir * 0.2, 0.6).scale.set(0.6, 1.6, 0.6);
        break;
      }
      case 'temple': { // temple à degrés envahi par la jungle (repère)
        var c1 = 0x7E8A72, c2 = 0x8C9480;
        for (var k = 0; k < 4; k++) add(new T.BoxGeometry(7 - k * 1.5, 1.2, 7 - k * 1.5), k % 2 ? c1 : c2, 0, 0.6 + k * 1.2, 0);
        add(new T.BoxGeometry(1.8, 1.6, 1.8), c2, 0, 5.6, 0);
        add(new T.BoxGeometry(0.7, 1.0, 0.05), 0x2A2A22, 0, 5.4, 0.92);
        for (var k = 0; k < 8; k++) add(new T.BoxGeometry(1.4, 0.3, 0.5), c1, 0, 0.15 + k * 0.6, 3.6 - k * 0.42);
        for (var k = 0; k < 6; k++) add(new T.IcosahedronGeometry(0.5 + rnd() * 0.4, 0), 0x2F8A3E, (rnd() - 0.5) * 6, 1 + rnd() * 3.5, (rnd() - 0.5) * 6);
        break;
      }
      default: return null;
    }
    grp.position.set(x, y - 0.03, zz);
    grp.rotation.y = yaw || 0;
    grp.scale.setScalar(s || 1);
    g.add(grp);
    return grp;
  }
  // Pont de pierre en dos d'âne au-dessus de la rivière, de x0 à x1 (z constant).
  function bridge(x0, x1, zz) {
    var n = 9, len = x1 - x0, y0 = height(x0, zz), y1 = height(x1, zz);
    for (var k = 0; k < n; k++) {
      var t = (k + 0.5) / n, x = x0 + len * t, y = y0 + (y1 - y0) * t + Math.sin(t * Math.PI) * 0.9;
      var seg = put(new T.BoxGeometry(len / n + 0.05, 0.3, 1.5), k % 2 ? 0x9A8E80 : 0xA89C8C, x, y, zz);
      seg.rotation.z = Math.cos(t * Math.PI) * 0.9 * Math.PI / len * 0.9;
      [-1, 1].forEach(function (sd) { put(new T.BoxGeometry(len / n + 0.05, 0.25, 0.15), 0x8A7E70, x, y + 0.25, zz + sd * 0.7); });
    }
  }
  var treeN = Math.round(B.treeCount * LZ / 164);
  for (var t = 0; t < treeN; t++) {
    var x = -44 + rnd() * 88, zz = zB + rnd() * LZ;
    var kind = pick(B.trees);
    var minD = kind === 'fern' || kind === 'bush' ? 2.0 : kind.indexOf('glb:') === 0 ? 4.6 : 3.2;
    if (B.wallSharp) minD = Math.max(minD, 5);
    if (!free(x, zz, minD)) continue;
    tree(kind, x, zz, 0.8 + rnd() * 0.7);
  }
  // Roseaux au bord des lacs.
  if (B.reeds) LAKES.forEach(function (L) {
    for (var r = 0; r < 26; r++) {
      var a = rnd() * 6.28, rx = L.x + Math.cos(a) * L.r * (1.0 + rnd() * 0.2), rz = L.z + Math.sin(a) * L.r * 1.25 * (1.0 + rnd() * 0.2);
      if (Math.abs(rx - pathX(rz)) < 1.6) continue;
      if (B.reedProp && r % 2) { prop(B.reedProp, rx, rz, 0.7 + rnd() * 0.3, rnd() * 6.28, 0, WATER_Y - 0.05); continue; }
      put(new T.CylinderGeometry(0.03, 0.04, 0.9, 4), 0x6E8F3E, rx, WATER_Y + 0.45, rz);
      put(new T.CylinderGeometry(0.06, 0.06, 0.22, 5), 0x6B4A33, rx, WATER_Y + 0.9, rz);
    }
  });
  // Rochers.
  var rockN = Math.round(B.rocks * LZ / 155);
  for (var r = 0; r < rockN; r++) {
    var rx = -40 + rnd() * 80, rz = zB + rnd() * LZ;
    if (!free(rx, rz, 1.8)) continue;
    if (B.rockProps && rnd() < 0.6) { tree('glb:' + B.rockProps[Math.floor(rnd() * B.rockProps.length)], rx, rz, 0.8 + rnd() * 0.5); continue; }
    var rs = 0.25 + rnd() * (B.wallSharp ? 1.2 : 0.6);
    var rc = B.rockCols[Math.floor(rnd() * B.rockCols.length)];
    put(new T.IcosahedronGeometry(rs, 0), rc, rx, height(rx, rz) + rs * 0.3, rz).rotation.set(rnd() * 3, rnd() * 3, 0);
  }
  // Petits décors semés : [genre, nombre par étape, écart mini au chemin, écart maxi].
  (B.scatter || []).forEach(function (S) {
    for (var n = 0; n < S[1]; n++) {
      var sz = zA - rnd() * LZ, sd = rnd() < 0.5 ? -1 : 1;
      var sx = pathX(sz) + sd * (S[2] + rnd() * (S[3] - S[2]));
      if (Math.abs(sx) > 44 || !free(sx, sz, S[2] * 0.8)) continue;
      tree(S[0], sx, sz, 0.85 + rnd() * 0.35);
    }
  });
  // Décors posés le long du chemin à intervalle régulier (lanternes…) : [genre, intervalle (0-1), écart].
  (B.pathProps || []).forEach(function (S) {
    for (var f = S[1] * (0.5 + 0.5 * (stage % 2)), n = 0; f < 0.98; f += S[1], n++) {
      var q = beside(f, n % 2 ? 1 : -1, S[2]);
      if (!free(q.x, q.z, S[2] * 0.7)) continue;
      big(S[0], q.x, q.z, 1, q.yaw);
    }
  });
  // Lacs : nénuphars, barques, ponton.
  if (B.lakeProps) LAKES.forEach(function (L, li) {
    var LP = B.lakeProps;
    for (var n = 0; n < (LP.lily || 0); n++) {
      var a = rnd() * 6.28, rr = L.r * (0.35 + rnd() * 0.6);
      prop('nenuphar', L.x + Math.cos(a) * rr, L.z + Math.sin(a) * rr * 1.25, 0.09 + rnd() * 0.04, rnd() * 6.28, 0, WATER_Y - 0.01);
    }
    if (LP.boats && rnd() < 0.75) {
      var bn = LP.boats[Math.floor(rnd() * LP.boats.length)], ba = rnd() * 6.28, br = L.r * 0.45;
      prop(bn, L.x + Math.cos(ba) * br, L.z + Math.sin(ba) * br, bn === 'barque' ? 0.55 : 1.7, rnd() * 6.28, 0, WATER_Y - (bn === 'barque' ? 0.2 : 0.45));
    }
    if (LP.dock && (li + stage) % 2 === 0) {
      // Ponton : part de la rive côté chemin, vers le centre du lac ; plancher juste au-dessus de l'eau.
      var px0 = pathX(L.z), dx = L.x - px0, dl = Math.abs(dx) || 1, len = 6.5, h = len / 2.78;
      var cx = L.x - dx / dl * (L.r * 1.25 - len * 0.38);
      prop(LP.dock, cx, L.z, h, Math.atan2(dx / dl, 0), 0, WATER_Y + 0.22 - h * 0.49);
    }
  });
  // Ponts de pierre au-dessus de la rivière (à côté du chemin).
  if (B.water === 'river') (B.bridges || []).forEach(function (f) {
    var q = beside(f, 1, 0), zz = q.z, x0 = pathX(zz) + 1.0, x1 = riverX(zz) + 1.9;
    bridge(x0, x1, zz);
  });
  // Fleurs (ou feuilles mortes, braises…) le long du chemin.
  for (var f = 0; f < B.flowerCount; f++) {
    var pz = zA - rnd() * LZ, side = rnd() < 0.5 ? -1 : 1;
    var fx = pathX(pz) + side * (1.3 + rnd() * 3.5);
    if (!free(fx, pz, 1.2)) continue;
    var fc = B.flowers[f % B.flowers.length];
    var fm = put(new T.OctahedronGeometry(B.leafFlowers ? 0.12 : 0.09, 0), fc, fx, height(fx, pz) + (B.leafFlowers ? 0.05 : 0.12), pz, B.glowFlowers || 0.15);
    if (B.leafFlowers) fm.scale.set(1, 0.25, 1);
  }
  // Toundra : congères le long du chemin.
  if (B.water === 'ice') for (var sn = 0; sn < 90; sn++) {
    var sz = zA - rnd() * LZ, ss = rnd() < 0.5 ? -1 : 1;
    var sx = pathX(sz) + ss * (1.5 + rnd() * 6);
    if (!free(sx, sz, 1.3)) continue;
    var sr = 0.3 + rnd() * 0.6;
    put(new T.SphereGeometry(sr, 6, 3, 0, Math.PI * 2, 0, Math.PI / 2), 0xF7FAFC, sx, height(sx, sz) - 0.05, sz).scale.set(1.6, 0.6, 1.2);
  }

  // Éléments communs à tous les biomes.
  var wood = B.wood || 0x7A5A3E;
  // Panneaux indicateurs en bois (deux flèches).
  (B.signs || [0.1, 0.65]).forEach(function (f, n) {
    var q = beside(f, n % 2 ? -1 : 1, 1.9), py = height(q.x, q.z);
    put(new T.CylinderGeometry(0.06, 0.07, 2.0, 6), wood, q.x, py + 1.0, q.z);
    // Flèches en biais (vers l'avant et vers l'arrière, côté campagne) : lisibles depuis le chemin.
    [[1.65, 1, 0xF2E3C2], [1.3, -1, 0xC6F432]].forEach(function (a) {
      var dir = a[1], gx = q.tx * dir * 0.6 + q.nx * -0.8, gz = q.tz * dir * 0.6 + q.nz * -0.8;
      var bx = q.x + gx * 0.38, bz = q.z + gz * 0.38;
      var board = put(new T.BoxGeometry(0.62, 0.2, 0.05), a[2], bx, py + a[0], bz, a[2] === 0xC6F432 ? 0.25 : 0);
      board.rotation.y = Math.atan2(-gz, gx);
      var tip = put(new T.ConeGeometry(0.14, 0.2, 3), a[2], q.x + gx * 0.78, py + a[0], q.z + gz * 0.78, a[2] === 0xC6F432 ? 0.25 : 0);
      tip.rotation.set(0, Math.atan2(-gz, gx), -Math.PI / 2);
    });
  });
  // Clôtures en bois le long du chemin.
  forStage(B.fences, true, function (Fe) { return [1 - Fe[1], 1 - Fe[0], -Fe[2]]; }).forEach(function (Fe) {
    var a = beside(Fe[0], Fe[2], 1.8).i, b = beside(Fe[1], Fe[2], 1.8).i, prev = null;
    for (var i = a; i <= b; i += 3) {
      var p0 = path[i], p1 = path[Math.min(path.length - 1, i + 1)];
      var tx = p1.x - p0.x, tz = p1.z - p0.z, l = Math.hypot(tx, tz) || 1;
      var x = p0.x - tz / l * Fe[2] * 1.8, z = p0.z + tx / l * Fe[2] * 1.8, y = height(x, z);
      put(new T.BoxGeometry(0.1, 0.8, 0.1), wood, x, y + 0.38, z);
      if (prev) {
        var dx = x - prev.x, dz = z - prev.z, dl = Math.hypot(dx, dz);
        [0.32, 0.62].forEach(function (hh) {
          var rail = put(new T.BoxGeometry(0.05, 0.07, dl), 0xA07E58, (x + prev.x) / 2, (y + prev.y) / 2 + hh, (z + prev.z) / 2);
          rail.rotation.y = Math.atan2(dx, dz);
          rail.rotation.x = -Math.atan2(y - prev.y, dl);
        });
      }
      prev = { x: x, y: y, z: z };
    }
  });
  // Bottes de foin.
  forStage(B.hay, true, function (H) { return [1 - H[0], -H[1], H[2]]; }).forEach(function (H) {
    var q = beside(H[0], H[1], H[2]), py = height(q.x, q.z);
    var bale = put(new T.CylinderGeometry(0.55, 0.55, 0.9, 10), 0xE2C26A, q.x, py + 0.5, q.z);
    bale.rotation.set(0, rnd() * 3, Math.PI / 2);
    var ring = put(new T.CylinderGeometry(0.4, 0.4, 0.92, 10), 0xC9A752, q.x, py + 0.5, q.z);
    ring.rotation.copy(bale.rotation);
  });
  // Bancs.
  forStage(B.benches, true, function (Bn) { return [1 - Bn[0], -Bn[1]]; }).forEach(function (Bn) {
    var q = beside(Bn[0], Bn[1], 2.3), py = height(q.x, q.z);
    var seat = put(new T.BoxGeometry(1.3, 0.08, 0.4), 0xA07E58, q.x, py + 0.45, q.z);
    seat.rotation.y = q.yaw;
    var back = put(new T.BoxGeometry(1.3, 0.35, 0.06), 0xA07E58, q.x - q.nx * 0.2, py + 0.72, q.z - q.nz * 0.2);
    back.rotation.y = q.yaw;
    [-0.55, 0.55].forEach(function (o) {
      put(new T.BoxGeometry(0.08, 0.45, 0.4), wood, q.x + q.tx * o, py + 0.22, q.z + q.tz * o).rotation.y = q.yaw;
    });
  });
  // Coordonnées locales de l'étape : z de 0 (début) à -STAGE_LZ (fin).
  g.position.z = stage * LZ;
  path.forEach(function (v) { v.z += stage * LZ; });
  return { group: g, path: path };
}

// Décor lointain d'un biome (montagnes, mesas, volcans, îles flottantes), centré sur l'origine :
// l'app le fait suivre la caméra, il paraît donc infiniment loin.
function buildTrailHorizon(T, biomeId) {
  var B = TRAIL_BIOMES[biomeId || 'prairie'];
  var seed = B.seed * 3 + 1;
  function rnd() { seed = (seed * 16807) % 2147483647; return (seed - 1) / 2147483646; }
  var g = new T.Group(), mats = {};
  function M(col, em) {
    var k = col + '_' + (em || 0);
    if (!mats[k]) mats[k] = new T.MeshStandardMaterial({ color: col, flatShading: true, roughness: 0.9, emissive: em ? col : 0, emissiveIntensity: em || 0 });
    return mats[k];
  }
  function put(geo, col, x, y, z, em) { var m = new T.Mesh(geo, M(col, em)); m.position.set(x, y, z); g.add(m); return m; }
  // Horizon : montagnes enneigées, mesas ou volcans.
  var big = B.bigMountains || 1;
  // Tout autour (l'app centre ce décor sur la caméra) ; un peu plus dense devant (-z).
  for (var m = 0; m < 30; m++) {
    var an = m / 30 * Math.PI * 2 + (rnd() - 0.5) * 0.12;
    var dist = 235 + rnd() * 45;
    var mx = Math.cos(an) * dist, mz = Math.sin(an) * dist;
    var mcol = B.mountCols[Math.floor(rnd() * B.mountCols.length)];
    if (B.mountains === 'mesa') {
      var mh = 22 + rnd() * 26, mr = 26 + rnd() * 26;
      var me = put(new T.CylinderGeometry(mr * 0.8, mr, mh, 7), mcol, mx, mh / 2 - 4, mz);
      me.rotation.y = rnd() * 3;
      put(new T.CylinderGeometry(mr * 0.8, mr * 0.8, 1.2, 7), B.cap, mx, mh - 4 + 0.6, mz).rotation.y = me.rotation.y;
      continue;
    }
    var h = (55 + rnd() * 40) * big, rad = (42 + rnd() * 22) * Math.sqrt(big);
    var mt = put(new T.ConeGeometry(rad, h, 7), mcol, mx, h / 2 - 4, mz);
    mt.rotation.y = rnd() * 3;
    if (B.mountains === 'volcano') {
      if (m % 4 === 1) {
        // Cratère rougeoyant + panache de fumée.
        put(new T.ConeGeometry(rad * 0.22, h * 0.12, 7), B.cap, mx, h - 4 - h * 0.06, mz, 1.4).rotation.y = mt.rotation.y;
        for (var sm = 0; sm < 4; sm++) put(new T.IcosahedronGeometry(rad * (0.18 + sm * 0.07), 0), 0x4A4442, mx + sm * 4, h - 4 + 6 + sm * 9, mz);
      }
      continue;
    }
    if (B.mountains === 'snowy' || m % 3 === 0) {
      var cap = put(new T.ConeGeometry(rad * 0.32, h * 0.32, 7), B.cap, mx, h - 4 - h * 0.16 + 0.05, mz);
      cap.rotation.y = mt.rotation.y;
    }
  }
  // Cimes célestes : îles flottantes dans le ciel.
  if (B.floating) for (var fi = 0; fi < 9; fi++) {
    var fa2 = fi / 9 * Math.PI * 2 + rnd() * 0.3, fd = 110 + rnd() * 70;
    var ix = Math.cos(fa2) * fd, iz = Math.sin(fa2) * fd, iy = 22 + rnd() * 26, ir = 4 + rnd() * 6;
    put(new T.ConeGeometry(ir, ir * 1.6, 7), 0x8A8F9A, ix, iy - ir * 0.8, iz).rotation.x = Math.PI;
    put(new T.CylinderGeometry(ir, ir, 0.8, 7), 0x7FA88E, ix, iy + 0.4, iz);
    put(new T.ConeGeometry(ir * 0.25, ir * 0.6, 7), 0x2E6B45, ix + ir * 0.3, iy + ir * 0.35, iz);
  }

  return { group: g };
}

// Éléments placés par l'app selon la vraie position : borne km (sommets « compagnon »)
// et arche d'arrivée (sommets « décor »). Borne : face vers +z ; arche : en travers de -z.
function buildTrailCommon(T) {
  var mats = {};
  function M(col, em) {
    var k = col + '_' + (em || 0);
    if (!mats[k]) mats[k] = new T.MeshStandardMaterial({ color: col, flatShading: true, roughness: 0.9, emissive: em ? col : 0, emissiveIntensity: em || 0 });
    return mats[k];
  }
  var marker = new T.Group(), arch = new T.Group();
  function putIn(g, geo, col, x, y, z, em) { var m = new T.Mesh(geo, M(col, em)); m.position.set(x, y, z); g.add(m); return m; }
  // Borne kilométrique : pierre blanche, tête rouge, bande lime.
  putIn(marker, new T.BoxGeometry(0.42, 0.55, 0.2), 0xF2EFE6, 0, 0.27, 0);
  var head = putIn(marker, new T.CylinderGeometry(0.21, 0.21, 0.205, 10, 1, false, 0, Math.PI), 0xD8443C, 0, 0.545, 0, 0.12);
  head.rotation.set(0, Math.PI / 2, Math.PI / 2);
  head.rotateY(Math.PI / 2);
  putIn(marker, new T.BoxGeometry(0.43, 0.06, 0.21), 0xC6F432, 0, 0.4, 0, 0.3);
  // Arche d'arrivée.
  [-1, 1].forEach(function (s) { putIn(arch, new T.CylinderGeometry(0.09, 0.1, 2.6, 6), 0xE8E2D4, s * 1.4, 1.3, -0.6); });
  putIn(arch, new T.BoxGeometry(3.0, 0.45, 0.12), 0xC6F432, 0, 2.55, -0.6, 0.4);
  return { marker: marker, arch: arch };
}
