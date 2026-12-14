package com.harroyuz.bemanichartviewer.data

// Public player IDs and durations, matched to stable chart keys. Audio is fetched only on demand.
internal val recordings = mapOf(
    Game.IIDX to mapOf(
        "_and_int" to Music.Recording(96837, 115), // & Intelligence
        "afterimg" to Music.Recording(97137, 114), // Afterimage d'Automne
        "ageha" to Music.Recording(113462, 118), // AGEHA
        "bmaniacs" to Music.Recording(55460, 117), // Bad Maniacs
        "blackjcl" to Music.Recording(97138, 108), // BLACK JACKAL
        "blossom" to Music.Recording(97139, 121), // BLO§OM
        "bluerain" to Music.Recording(63119, 114), // Blue Rain
        "blue_str" to Music.Recording(47139, 106), // BLUE STRAGGLER
        "candygal" to Music.Recording(63120, 120), // Candy Galy
        "carmina" to Music.Recording(97142, 120), // Carmina
        "carryme" to Music.Recording(97141, 121), // Carry Me Away
        "catchfir" to Music.Recording(97140, 118), // Catch Our Fire!
        "cocookie" to Music.Recording(55462, 111), // Colorful Cookie
        "contract" to Music.Recording(58506, 103), // CONTRACT
        "cosmicat" to Music.Recording(64456, 126), // Cosmic Cat
        "ccrystal" to Music.Recording(58217, 112), // Critical Crystal
        "d_eagle" to Music.Recording(55281, 117), // D
        "donkdonk" to Music.Recording(83770, 120), // Donkey Donk
        "due_tmrw" to Music.Recording(124974, 97), // DUE TOMORROW
        "elecreat" to Music.Recording(47128, 123, 408), // Elemental Creation
        "extrmach" to Music.Recording(46079, 116), // EXTREME MACH COLLIDER
        "f_amuro" to Music.Recording(54927, 110), // F
        "flashes" to Music.Recording(64131, 112), // Flashes
        "gaia" to Music.Recording(46077, 118), // GAIA
        "gigadel" to Music.Recording(64458, 122), // gigadelic
        "goldrush" to Music.Recording(63139, 95), // GOLD RUSH
        "gravigzr" to Music.Recording(55478, 108), // Gravigazer
        "haeretic" to Music.Recording(54928, 106), // HAERETICUS
        "hyena" to Music.Recording(54550, 116), // HYENA
        "icarus" to Music.Recording(55282, 124), // ICARUS
        "illegal" to Music.Recording(113464, 123), // Illegal Function Call
        "inheaven" to Music.Recording(58208, 116), // In Heaven
        "_nine_ix" to Music.Recording(55468, 120), // IX
        "kailua" to Music.Recording(55469, 107), // Kailua
        "mendes" to Music.Recording(55470, 108), // MENDES
        "mermaid" to Music.Recording(97063, 117), // Mermaid Girl
        "monkeybs" to Music.Recording(64500, 114), // Monkey Business
        "paralost" to Music.Recording(58203, 126), // PARADISE LOST
        "pharaoh" to Music.Recording(63128, 98), // Pharaoh
        "posesion" to Music.Recording(54551, 104), // POSSESSION
        "proof_of" to Music.Recording(54542, 128), // Proof of the existence
        "raam" to Music.Recording(58222, 102), // ra'am
        "red_fmj" to Music.Recording(63129, 118), // Red. by Full Metal Jacket
        "saberwng" to Music.Recording(61889, 105), // SABER WING
        "soljob2" to Music.Recording(55284, 119), // Sol Cosine Job 2
        "squeeze" to Music.Recording(50798, 103), // Squeeze
        "stneedle" to Music.Recording(58205, 113), // STEEL NEEDLE
        "strycatz" to Music.Recording(83651, 122), // StrayedCatz
        "synergy" to Music.Recording(58225, 109), // Synergy For Angels
        "w_walker" to Music.Recording(58227, 122), // WONDER WALKER
        "_x7xl" to Music.Recording(55482, 125), // X↑X↓
        "_howrice" to Music.Recording(58221, 115, 40), // お米の美味しい炊き方、そしてお米を食べることによるその効果。
    ),
    Game.DDR to mapOf(
        "blld8o09oQo80PIIoIdbP9688DIqlbdb" to Music.Recording(97137, 114), // Afterimage d'Automne
        "9O1O0o8O1qbQ08Q961Ib1iOIDPQid109" to Music.Recording(113461, 99), // Another Phase
        "D89QP18016o01qoOi60I6Q19dlOQPbdo" to Music.Recording(72860, 96), // Anti-Matter
        "6O9O0ooOb8O8Q6D0ldqi1O8o6891Iq86" to Music.Recording(55460, 117), // Bad Maniacs
        "OO1oqdIPP80QdoP11QP61OdDb0lI1qIq" to Music.Recording(97138, 108), // BLACK JACKAL
        "8IdlOq1qI8OO1PP88I6olPiI6IqqqIIO" to Music.Recording(64499, 97), // Blew My Mind
        "OPbqldiq0dQIo1011086IOl1qbOloOl9" to Music.Recording(120851, 90), // CANDY☆
        "P6id8qqolbP0oqO060OOqbl60DI9iQoQ" to Music.Recording(97140, 118), // Catch Our Fire!
        "il0QbI6IOIidllO108olqd8i9Pb1Oq8Q" to Music.Recording(42031, 107), // Decade
        "OiIOPd80d9PQQIbidO6ObioboO88OD9l" to Music.Recording(47128, 123, 408), // Elemental Creation
        "iOPbIi1b99819b9QiD8QbdPbq0DqO0DO" to Music.Recording(120838, 93), // exotic ethnic
        "idIibqoooOlQ1DId8lOidd6il0bdoql8" to Music.Recording(46077, 118), // GAIA
        "ib8o1iD68il66olQ1lddIPi0lIb9dd1I" to Music.Recording(63139, 95), // GOLD RUSH
        "6Oi66iq9bqi8bDI6l6lPdqDObo1i9lDl" to Music.Recording(54550, 116), // HYENA
        "1Ob1I0do8Iq6QqP6PQIiddD18dqDP9oo" to Music.Recording(113464, 123), // Illegal Function Call
        "00obPO6oPIPOoD9qb0dIl6q6D8P6o9bI" to Music.Recording(55468, 120), // IX
        "6P18lOliIQqIO6Di0PP8iDlDQ01b0o0q" to Music.Recording(120855, 91), // MAX 300
        "OQol16I968Q8bDoQd80i90oQQbqOdbdP" to Music.Recording(60978, 93), // MAXIMIZER
        "61QQi8i9Iliq66IOq1ib888b666o08O8" to Music.Recording(97063, 117), // Mermaid Girl
        "bD1DbibPIq9IIlQd0OIIl0o91QI1il69" to Music.Recording(64500, 114), // Monkey Business
        "68iQ9666QIQP1IOQbbd9989DQQ1D0dOl" to Music.Recording(113458, 91), // PARANOIA survivor MAX
        "O09lbd0I8D0DI08O06l6iiI0i11I1iIb" to Music.Recording(29080, 88), // Pink Rose
        "q6di1DQbi88i9QlPol1iIPbb8lP1qP1b" to Music.Recording(54551, 104), // POSSESSION
        "iqOqI9bQl1Q0qDb0086Dd80OOi80P166" to Music.Recording(54542, 128), // Proof of the existence
        "0b8lD690qQO1bDOib1IqiO0OO169o9IQ" to Music.Recording(63129, 118), // Red. by Full Metal Jacket
        "dIQDOoO80odDP8OiOQIQ9oI0o99OdQDQ" to Music.Recording(61889, 105), // SABER WING
        "D9I8d1PDOQ8QqP1o1IIi0o8d6660ddOQ" to Music.Recording(50798, 103), // Squeeze
        "li6dD9b8dboOd9bbqli886lDl08IPQ00" to Music.Recording(83651, 122), // StrayedCatz
        "b9IoO68b1Qd9I6O8qqoo6q1o8DQ8l9lo" to Music.Recording(58225, 109), // Synergy For Angels
        "0ODl10P0O10D1OQID91QiPlQd988bio8" to Music.Recording(54684, 104), // TYCOON
        "9I00D9Id61iD6QP8i8Dd6698PoQ9bdi9" to Music.Recording(58221, 115, 1300), // お米の美味しい炊き方、そしてお米を食べることによるその効果。
    ),
    Game.GTDR to mapOf(
        "2593" to Music.Recording(97137, 114), // Afterimage d'Automne
        "2545" to Music.Recording(97140, 118), // Catch Our Fire!
        "2109" to Music.Recording(46074, 117), // GAIA -GITADORA EDITION-
        "2148" to Music.Recording(55481, 104), // Squeeze -GITADORA Mix-
        "1706" to Music.Recording(110603, 114), // X-treme Grade
        "2105" to Music.Recording(58221, 115, 1304), // お米の美味しい炊き方、そしてお米を食べることによるその効果。
    ),
    Game.SDVX to mapOf(
        "1488" to Music.Recording(97137, 114), // Afterimage d'Automne
        "2359" to Music.Recording(72860, 96), // Anti-Matter
        "986" to Music.Recording(97141, 121), // Carry Me Away
        "1334" to Music.Recording(97140, 118), // Catch Our Fire!
        "1316" to Music.Recording(47128, 123, 972), // Elemental Creation
        "1325" to Music.Recording(46077, 118), // GAIA
        "381" to Music.Recording(54550, 116), // HYENA
        "393" to Music.Recording(55468, 120), // IX
        "2360" to Music.Recording(97063, 117), // Mermaid Girl
        "6" to Music.Recording(54683, 99, 1116), // PULSE LASER
        "392" to Music.Recording(50798, 103), // Squeeze
        "1809" to Music.Recording(58205, 113), // STEEL NEEDLE
        "919" to Music.Recording(83651, 122), // StrayedCatz
        "1323" to Music.Recording(58225, 109), // Synergy For Angels
        "39" to Music.Recording(54684, 104), // TYCOON
        "1321" to Music.Recording(58221, 115, 672), // お米の美味しい炊き方、そしてお米を食べることによるその効果。
    ),
)
