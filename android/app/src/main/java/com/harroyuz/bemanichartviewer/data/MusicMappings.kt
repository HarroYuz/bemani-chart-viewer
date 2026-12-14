package com.harroyuz.bemanichartviewer.data

// Offsets in chart time, measured against the DTX track start across three sections.
internal fun musicMappings(): Map<Game, Map<String, Music>> = mapOf(
    Game.IIDX to mapOf(
        "afterimg" to Music.Ensemble("2593", 0), // Afterimage d'automne
        "aftrmath" to Music.Ensemble("2727", 0), // Aftermath
        "agnusdei" to Music.Ensemble("0905", 0), // Agnus Dei
        "b_a_hero" to Music.Ensemble("2465", 0), // Be a Hero!
        "catchfir" to Music.Ensemble("2545", 0), // Catch Our Fire!
        "chronos" to Music.Ensemble("1620", 0), // Chronos
        "cleopatr" to Music.Ensemble("2186", 0), // Cleopatrysm
        "concert" to Music.Ensemble("0619", 0), // Concertino in Blue
        "concertd" to Music.Ensemble("0619", 0), // Concertino in Blue
        "daydream" to Music.Ensemble("0305", 3000), // DAY DREAM
        "empatic" to Music.Ensemble("2108", 0), // Empathetic
        "faketime" to Music.Ensemble("2978", 0), // FAKE TIME
        "harmonia" to Music.Ensemble("2825", 0), // Harmonia
        "idola" to Music.Ensemble("2192", 0), // Idola
        "inbreeze" to Music.Ensemble("2266", 0), // In The Breeze
        "jetwindy" to Music.Ensemble("2659", 894), // Jetcoaster Windy
        "kaiserph" to Music.Ensemble("1701", 0), // KAISER PHOENIX
        "khamenbr" to Music.Ensemble("2198", 1334), // KHAMEN BREAK
        "likevamp" to Music.Ensemble("2718", 0), // LIKE A VAMPIRE
        "memories" to Music.Ensemble("0965", -1278), // memories
        "punisher" to Music.Ensemble("2146", 1333), // PUNISHER
        "re_gene" to Music.Ensemble("2129", 0), // Re:GENERATION
        "rozaanda" to Music.Ensemble("2355", 0), // ROZA DE ANDALUCIA
        "sixproof" to Music.Ensemble("2590", 0), // Six String Proof
        "sinistra" to Music.Ensemble("2144", 0), // Stella Sinistra
        "stulti" to Music.Ensemble("2103", 0), // STULTI
        "sheroine" to Music.Ensemble("2962", 0), // SUPER HEROINE!!
        "tizona" to Music.Ensemble("1216", 0), // Tizona d'El Cid
        "toxicvib" to Music.Ensemble("2189", -1218), // TOXIC VIBRATION
        "trill_g" to Music.Ensemble("2597", 0), // Trill auf G
        "volaquas" to Music.Excerpt("ichika_02", 84876, 10000), // VOLAQUAS
        "_omylove" to Music.Ensemble("2594", 0), // おーまい！らぶりー！すうぃーてぃ！だーりん！
        "_howrice" to Music.Ensemble("2105", -1263), // お米の美味しい炊き方、そしてお米を食べることによるその効果。
        "_ope_143" to Music.Ensemble("2680", 0), // ここからよろしく大作戦143
        "_tamayra" to Music.Ensemble("0752", 0), // たまゆら
        "_gyalaxy" to Music.Ensemble("3013", 0), // ギャ・ギャ・ギャ・ギャラクシー！
        "_spbaban" to Music.Ensemble("2719", 0), // スーパー戦湯ババンバーン
        "_deadbal" to Music.Ensemble("2149", 0), // デッドボヲルdeホームラン
        "_bamboos" to Music.Ensemble("2188", 0), // バンブーソード・ガール
        "_pfeater" to Music.Ensemble("2878", 0), // パーフェクトイーター
        "_hima_cs" to Music.Ensemble("0916", 0), // ヒマワリ
        "_hima_gd" to Music.Ensemble("0916", 0), // ヒマワリ
        "_mid_war" to Music.Ensemble("2598", 0), // ミッドナイト☆WAR
        "_m_resid" to Music.Ensemble("1308", -418), // ミラージュ・レジデンス
        "_rankerk" to Music.Ensemble("2626", 0), // ランカーキラーガール
        "_rintost" to Music.Ensemble("1530", 0), // 凛として咲く花の如く
        "_gennote" to Music.Ensemble("2106", 0), // 創世ノート
        "_kodomo" to Music.Ensemble("0504", 0), // 子供の落書き帳
        "_sripple" to Music.Ensemble("2154", 1142), // 少年リップルズ
        "_gensouk" to Music.Ensemble("2173", 0), // 幻想系世界修復少女
        "_dmsinko" to Music.Ensemble("2961", 0), // 弾幕信仰
        "_osenju" to Music.Ensemble("2197", 1602), // 御千手メディテーション
        "_dadada" to Music.Ensemble("2887", 0), // 打打打打打打打打打打
        "_meikyou" to Music.Ensemble("1010", 0), // 明鏡止水
        "_seiten" to Music.Ensemble("2102", 0), // 晴天Bon Voyage
        "_zanzoni" to Music.Ensemble("2960", 0), // 残像ニ繋ガレタ追憶ノHIDEAWAY
        "_dowakai" to Music.Ensemble("2200", 0), // 童話回廊
        "_njihana" to Music.Ensemble("2104", 0), // 虹色の花
        "_howbase" to Music.Ensemble("2150", 0), // 野球の遊び方　そしてその歴史　～決定版～
        "_heisoku" to Music.Ensemble("2959", 0), // 閉塞的フレーション
        "_krokami" to Music.Ensemble("1868", 0), // 黒髪乱れし修羅となりて
    ),
    Game.DDR to mapOf(
        "0IIO08bII0QQDOdobqbl8Ib8Q8O8q1li" to Music.Ensemble("2572", 0), // 50th Memorial Songs -Flagship medley-
        "D0iDbio81PIbI8dD6QOIP9IidDOP0PDP" to Music.Ensemble("2571", 0), // 50th Memorial Songs -The BEMANI History-
        "l1ODQ1bO9POQ6d8O0Iobbio11qb6O6bd" to Music.Ensemble("2573", 0), // 50th Memorial Songs -二人の時 ～under the cherry blossoms～-
        "QO69qib8Q61lqbO8QI0dODo8D1b6Iqlq" to Music.Ensemble("2821", 0), // Awakening Wings
        "dOb880lOloIIod00PQ1iQOQqlOOQ0Ql0" to Music.Ensemble("2465", 0), // Be a Hero!
        "P6id8qqolbP0oqO060OOqbl60DI9iQoQ" to Music.Ensemble("2545", 0), // Catch Our Fire!
        "P8DQP9QIioPdi9IO6q0100PlQOIl86I9" to Music.Ensemble("1620", 0), // Chronos
        "qoD0olPq6qbOi6bbPllOib0q1i16iI1O" to Music.Ensemble("0619", 1714), // Concertino in Blue
        "1i10oIqlooQbOqO9qiodbIliilP1I06b" to Music.Ensemble("2108", 0), // Empathetic
        "P1D0q8O1QblDOQP96QQolql9QII0i6Pb" to Music.Ensemble("2817", 1326), // Four Leaves
        "DlQ190o8bqO8oOQ0Iqloql6lIlPP9qO9" to Music.Ensemble("2825", 0), // Harmonia
        "1I9ODbQ81qi1006QoQI6d6dbd9iiPD9O" to Music.Ensemble("2192", 0), // Idola
        "o1dbD61Qi98O60liQQ91d8O16I86dqDd" to Music.Ensemble("2266", 0), // In The Breeze
        "qD1I6qqll88q9dq9PoloD68lqddIDo6O" to Music.Ensemble("2659", 894), // Jetcoaster Windy
        "Qq8bbbqO6qQ1DPODd16oi1QDQoQ9b8DO" to Music.Ensemble("2198", 0), // KHAMEN BREAK
        "ooiqoi6Q0dil6b10QOq8DiOIiq9iQb10" to Music.Ensemble("2718", 0), // LIKE A VAMPIRE
        "99q8i8bPldDbio919ob0DPi0bqdIoobi" to Music.Ensemble("2507", 0), // Puberty Dysthymia
        "IIDiDdQ1d6bIqbld9IdO106POdiPO6PO" to Music.Ensemble("2146", 0), // PUNISHER
        "ODdoiODodb0ddIP06IqDQdl100q0dIP6" to Music.Ensemble("2129", 1362), // Re:GENERATION
        "ODd6QDIIdi6ild0O8lqIdl0oiQ98669l" to Music.Ensemble("2651", 0), // ROOM
        "D6o8lIiDQ80oi6iIbiP9DlOPIl0Q8d69" to Music.Ensemble("2590", 0), // Six String Proof
        "OPQQo1idQoqOq88lIPOQo6DooiP8QO9d" to Music.Ensemble("2144", 0), // Stella Sinistra
        "oo6iiQQbqQ98D9oP6OQPibIqIPd66Qb0" to Music.Ensemble("2103", 0), // STULTI
        "d1bdqOI8IPIO8i00Plq09d189lIbIo0I" to Music.Ensemble("2962", 0), // SUPER HEROINE!!
        "lO68Q0iPIOiOIDDd8dOPoiql9OI81DQ0" to Music.Ensemble("0403", 0), // The Least 100sec
        "oIOq6lQQPoD1q11Qiq6dDI6l8DdoQ169" to Music.Ensemble("0920", 1674), // Timepiece phase II
        "0lIIil06b8q819P9lDil09o6qlqo9I1i" to Music.Ensemble("2597", 0), // Trill auf G
        "QldQ19DlqDbq1l091q0l1Q1qD6ldQ6qi" to Music.Excerpt("ichika_02", 84876, 10000), // VOLAQUAS
        "qdbO199oIDIbQ61iDQIPObOPQOIDP68i" to Music.Ensemble("2818", 0), // White Stream
        "PP0P9ilQb1o160O6O6PqQIl60oDi8Db6" to Music.Ensemble("3014", 2450), // あおばの足音
        "lqI8DD9Plq6IO8P8P6Pl8Di98DlI9oP8" to Music.Ensemble("2594", 0), // おーまい！らぶりー！すうぃーてぃ！だーりん！
        "9I00D9Id61iD6QP8i8Dd6698PoQ9bdi9" to Music.Ensemble("2105", -5), // お米の美味しい炊き方、そしてお米を食べることによるその効果。
        "biqbD9I9q9D16i0i1Idb9d111l1QDq86" to Music.Ensemble("2099", 0), // ちくわパフェだよ☆ＣＫＰ
        "I8qDQbQoiPPi9D1bdQ6iOlqb0Il9DlI0" to Music.Ensemble("2899", -586), // ちくわパフェだよ☆ＣＫＰ (Yvya Remix)
        "db1DlQ9qqI8PiqPD6q88O1P8PDbP11dq" to Music.Ensemble("2035", 0), // めうめうぺったんたん！！
        "6iqOPoP6lQi8ilD10o8ol11DQbqooOqP" to Music.Ensemble("3015", 0), // アイスクリームマジック
        "6DibIbiiDlq1OiI6QOlPlO1loQOiDb1q" to Music.Ensemble("2130", 0), // カタルシスの月
        "boqo0IoO8DodOl99Q8P8qOi8PqDq11b1" to Music.Ensemble("2719", 0), // スーパー戦湯ババンバーン
        "IQ0ID09qD6O1oOdIq0oilI8I8l9DlP9b" to Music.Ensemble("2093", 0), // セツナトリップ
        "iQP6PI8oDQi1OPQObDQO1IIP9I8i0I1o" to Music.Ensemble("2475", 0), // チョコレートスマイル
        "lQ86Pod1b9oI8OiDDoId099di9OI8d9I" to Music.Ensemble("2149", 0), // デッドボヲルdeホームラン
        "160Oo1q8DolI6068lQi66OQbQ9Q8ODQI" to Music.Ensemble("2188", 1154), // バンブーソード・ガール
        "diq9D0qbI00iOOb69q6Q1Q90PQOlo6dl" to Music.Ensemble("2878", 0), // パーフェクトイーター
        "ObbOibP0ll9I00di6i9oO1qlIQbdD0ql" to Music.Ensemble("2739", 0), // ベビーステップ
        "I0qiD6Ob86D1oQOib81lID6Dll8iOOOP" to Music.Ensemble("2164", 0), // ホーンテッド★メイドランチ
        "0ddPq801D8PiiqO1oqoQbdOIQ9lQl11o" to Music.Ensemble("2145", 0), // マインド・ゲーム
        "D08lqQOPdOO6D6ll690Qd6PdbO111011" to Music.Ensemble("2626", 0), // ランカーキラーガール
        "9obIQOP8O1l0PQ0Oi1oPQI198o0Pd81o" to Music.Ensemble("2106", 0), // 創世ノート
        "QiboqIool99ol9Q0d08b68OIIiD89qqO" to Music.Ensemble("2668", -1238), // 叛逆のディスパレート
        "91dD6iqPO066do99169POPbQPbo9o6oq" to Music.Ensemble("2290", 0), // 地方創生☆チクワクティクス
        "QlID98Ddoi6O8lP8IQd6iid610011l60" to Music.Ensemble("2173", 0), // 幻想系世界修復少女
        "lDIO66Dqili0bD0Qo00iIlO6b100i8i0" to Music.Ensemble("2961", 1410), // 弾幕信仰
        "I606oqOODOdQoP0IQOdP6b0DPdb86ddO" to Music.Ensemble("2653", 26), // 御伽噺に幕切れを
        "ilD80b8QQl9Qo0PP0lQ00b8bO9Oqoobo" to Music.Ensemble("2197", 1602), // 御千手メディテーション
        "db6q6DlPd68bbQOOQ99OI1I9QD8PqDo8" to Music.Ensemble("2965", 1998), // 恋歌疾風！かるたクイーンいろは
        "PqOilI0ql6QDID6oo0Qb9iDo1doqQqPQ" to Music.Ensemble("2094", 0), // 放課後ストライド
        "I86OI9lQ1qQ66dPDlddo8PoPo01PO66i" to Music.Ensemble("2720", 0), // 斑咲花
        "I8diIQiPO90qDD60oQ0o669I99dI69DD" to Music.Ensemble("2102", 0), // 晴天Bon Voyage
        "Po8qD6i6io866qdQ00QbbO0i9I1qIO0O" to Music.Ensemble("2974", 1166), // 水槽のクジラ
        "Qq6D900bD60PddqqbdQb96Pd60918100" to Music.Ensemble("2228", 0), // 滅亡天使 † にこきゅっぴん
        "OoQoQIP06Doq1d88dDQQdlQ8i68Do9DO" to Music.Ensemble("2284", 2402), // 漆黒のスペシャルプリンセスサンデー
        "Pd1d96Q91oiboqb86DdddD68dbq81Pdo" to Music.Ensemble("2281", 0), // 激アツ☆マジヤバ☆チアガール
        "P160qOD09PQoOPI6iIOO69qDoqQl1qDQ" to Music.Ensemble("2737", 0), // 熱情のサパデアード
        "bo9l0Dl0PbqQQQ16Qq6bOOi68o0996Pq" to Music.Ensemble("1975", 0), // 紅焔
        "qlPqO10q6PliDQDbd01IP0b6iqO0bDb6" to Music.Ensemble("2650", 0), // 至上のラトゥーリア
        "Dl690bPIlIq0Ol1PdPbb9QO0I66lIqO0" to Music.Ensemble("2104", 0), // 虹色の花
        "Od08diDbdbl1Pi90QdO0ibqq8D111q9b" to Music.Ensemble("2662", 0), // 追憶のアリア
        "88lIDIi1Pi0IObl8D9oblqQ9PPdI1DqI" to Music.Ensemble("2204", 0), // 都会征服Girls☆
        "1dq6Oq918dIQb1doqQdbiPPPO9lIdl0P" to Music.Ensemble("2150", 0), // 野球の遊び方　そしてその歴史　～決定版～
        "Pbd01POIdQPdl6IDd6D6oP0006o6iO00" to Music.Ensemble("2959", 1362), // 閉塞的フレーション
        "l1lO999PqIboPQOD86PDQo1ol1iIiiOi" to Music.Ensemble("2738", 0), // 革命パッショネイト
        "16oDDIlP8bIODQ6Ql0881d9Qqdb19b98" to Music.Ensemble("2330", 0), // 黒髪乱れし修羅となりて～凛 edition～
    ),
    Game.SDVX to mapOf(
        "1431" to Music.Ensemble("2572", 0), // 50th Memorial Songs -Flagship medley-
        "1430" to Music.Ensemble("2573", 0), // 50th Memorial Songs -二人の時 ～under the cherry blossoms～-
        "1814" to Music.Ensemble("2727", 0), // Aftermath
        "1149" to Music.Ensemble("2465", 0), // Be a Hero!
        "1334" to Music.Ensemble("2545", 0), // Catch Our Fire!
        "492" to Music.Ensemble("2186", 0), // Cleopatrysm
        "1098" to Music.Ensemble("0619", 0), // Concertino in Blue
        "1324" to Music.Ensemble("2108", 0), // Empathetic
        "969" to Music.Ensemble("2817", 0), // Four Leaves
        "444" to Music.Ensemble("2192", 0), // Idola
        "686" to Music.Ensemble("2266", 0), // In The Breeze
        "1633" to Music.Ensemble("2659", 894), // Jetcoaster Windy
        "494" to Music.Ensemble("2198", 1334), // KHAMEN BREAK
        "1804" to Music.Ensemble("2718", 0), // LIKE A VAMPIRE
        "1263" to Music.Ensemble("2507", 0), // Puberty Dysthymia
        "380" to Music.Ensemble("2146", 0), // PUNISHER
        "1268" to Music.Ensemble("2512", 0), // Rejoin
        "1486" to Music.Ensemble("2590", 0), // Six String Proof
        "1319" to Music.Ensemble("2103", 0), // STULTI
        "2186" to Music.Ensemble("2962", 0), // SUPER HEROINE!!
        "689" to Music.Ensemble("2189", 0), // TOXIC VIBRATION
        "1482" to Music.Ensemble("2597", -638), // Trill auf G
        "1910" to Music.Excerpt("ichika_02", 84876, 10000), // VOLAQUAS
        "2241" to Music.Ensemble("3014", 0), // あおばの足音
        "1321" to Music.Ensemble("2105", -632), // お米の美味しい炊き方、そしてお米を食べることによるその効果。
        "2077" to Music.Ensemble("2899", -586), // ちくわパフェだよ☆ＣＫＰ (Yvya Remix)
        "710" to Music.Ensemble("2035", 0), // めうめうぺったんたん！！
        "2245" to Music.Ensemble("3015", 0), // アイスクリームマジック
        "844" to Music.Ensemble("2130", 0), // カタルシスの月
        "1424" to Music.Ensemble("2882", 0), // スイーツはとまらない♪
        "1805" to Music.Ensemble("2719", 642), // スーパー戦湯ババンバーン
        "2217" to Music.Ensemble("2475", 0), // チョコレートスマイル
        "443" to Music.Ensemble("2188", 1154), // バンブーソード・ガール
        "2059" to Music.Ensemble("2878", 0), // パーフェクトイーター
        "712" to Music.Ensemble("2164", 0), // ホーンテッド★メイドランチ
        "1481" to Music.Ensemble("2598", 0), // ミッドナイト☆WAR
        "1505" to Music.Ensemble("2626", 0), // ランカーキラーガール
        "275" to Music.Ensemble("3002", 0), // ロストワンの号哭
        "1322" to Music.Ensemble("2106", 0), // 創世ノート
        "1635" to Music.Ensemble("2668", -1238), // 叛逆のディスパレート
        "2338" to Music.Ensemble("2624", 0), // 天泣
        "2185" to Music.Ensemble("2961", 0), // 弾幕信仰
        "493" to Music.Ensemble("2197", 1602), // 御千手メディテーション
        "553" to Music.Ensemble("2887", 0), // 打打打打打打打打打打
        "322" to Music.Ensemble("2094", 0), // 放課後ストライド
        "1806" to Music.Ensemble("2720", 0), // 斑咲花
        "1262" to Music.Ensemble("2506", 0), // 星座が恋した瞬間を。
        "966" to Music.Ensemble("2974", 0), // 水槽のクジラ
        "776" to Music.Ensemble("2284", 1202), // 漆黒のスペシャルプリンセスサンデー
        "1425" to Music.Ensemble("2737", 0), // 熱情のサパデアード
        "2357" to Music.Ensemble("1975", 0), // 紅焔
        "1320" to Music.Ensemble("2104", 0), // 虹色の花
        "1634" to Music.Ensemble("2662", 0), // 追憶のアリア
        "713" to Music.Ensemble("2204", 0), // 都会征服Girls☆
        "2183" to Music.Ensemble("2959", 1362), // 閉塞的フレーション
        "1426" to Music.Ensemble("2738", 0), // 革命パッショネイト
        "847" to Music.Ensemble("2330", 0), // 黒髪乱れし修羅となりて～凛 edition～
    ),
)
