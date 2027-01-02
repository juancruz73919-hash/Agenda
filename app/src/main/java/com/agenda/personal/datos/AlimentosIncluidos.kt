package com.agenda.personal.datos

import com.agenda.personal.sinTildes
import kotlin.math.roundToInt

/**
 * Lo que trae la app, en orden: nombre, calorías, proteína, carbohidratos y grasa de cada 100 gramos.
 * Salen de la USDA National Nutrient Database for Standard Reference, versión 28, que es de dominio público.
 */
private const val DE_USDA = """
Arroz blanco cocido;130;2.7;28.2;0.3
Arroz integral cocido;123;2.7;25.6;1
Pasta cocida (espagueti, macarrones);158;5.8;30.9;0.9
Fideos al huevo cocidos;138;4.5;25.2;2.1
Quinua cocida;120;4.4;21.3;1.9
Avena en hojuelas, cruda;379;13.2;67.7;6.5
Avena cocida en agua;71;2.5;12;1.5
Cereal de maíz (corn flakes);357;7.5;84.1;0.4
Granola;489;13.7;53.9;24.3
Pan blanco tajado;266;8.8;49.4;3.3
Pan integral tajado;252;12.4;42.7;3.5
Pan de hamburguesa o de perro;279;9.8;50.1;3.9
Croissant;406;8.2;45.8;21
Galletas saladas (soda);418;9.5;74;8.6
Galletas María;406;7;70.5;10.6
Galletas con chispas de chocolate;492;5.1;65.4;24.7
Galletas de avena;450;6.2;68.7;18.1
Galletas wafer con crema;502;3.8;70.6;23.2
Tortilla de harina de trigo;297;8;49.3;7.6
Tortilla de maíz;218;5.7;44.6;2.9
Panqueques;227;6.4;28.3;9.7
Crispetas (palomitas) sin aceite;382;12;77.9;4.2
Crispetas (palomitas) con aceite y sal;500;9;57.2;28.1
Arepa de maíz;219;5.5;37.1;5.4
Empanada de carne frita;335;11.3;31.2;18.4
Fríjoles rojos cocidos;127;8.7;22.8;0.5
Fríjoles negros cocidos;132;8.9;23.7;0.5
Lentejas cocidas;116;9;20.1;0.4
Garbanzos cocidos;164;8.9;27.4;2.6
Arvejas cocidas;84;5.4;15.6;0.2
Soya cocida;172;18.2;8.4;9
Habas verdes cocidas;62;4.8;10.1;0.5
Tofu firme;78;9;2.9;4.2
Papa cocida sin cáscara;86;1.7;20;0.1
Papa cocida con cáscara;87;1.9;20.1;0.1
Papas a la francesa;312;3.4;41.4;14.7
Puré de papa;89;1.6;14.7;2.8
Papas fritas de paquete;532;6.4;53.8;34
Batata cocida;76;1.4;17.7;0.1
Plátano cocido;116;0.8;31.1;0.2
Plátano verde frito (patacón);309;1.5;49.2;11.8
Plátano maduro frito (tajadas);236;1.4;40.8;7.5
Platanitos de paquete;531;2.3;63.8;29.6
Yuca cruda;160;1.4;38.1;0.3
Yuca frita de paquete;515;1.3;69.2;25.9
Mazorca cocida (maíz tierno);97;3.3;21.7;1.4
Pechuga de pollo asada, sin piel;165;31;0;3.6
Pechuga de pollo cocida, sin piel;151;29;0;3
Pechuga de pollo apanada y frita;260;24.8;9;13.2
Muslo de pollo asado, sin piel;179;24.8;0;8.2
Muslo de pollo asado, con piel;232;23.3;0;14.7
Alas de pollo asadas, con piel;254;23.8;0;16.9
Pollo asado, con piel;239;27.3;0;13.6
Nuggets de pollo;260;12.4;16.3;16.1
Hígado de pollo cocido;167;24.5;0.9;6.5
Mollejas de pollo cocidas;154;30.4;0;2.7
Pechuga de pavo asada;136;29.5;0;2
Carne molida de res, a la plancha;204;25.2;0;10.7
Lomo de res a la parrilla;264;26.4;0;16.8
Sobrebarriga de res asada;192;27.7;0;8.2
Hígado de res frito;175;26.5;5.2;4.7
Lengua de res cocida;284;19.3;0;22.3
Callo de res cocido;94;11.7;2;4
Lomo de cerdo asado;209;28.6;0;9.6
Solomito de cerdo asado;143;26.2;0;3.5
Costilla de cerdo asada;361;20.9;0;30.9
Carne molida de cerdo cocida;289;26.7;0.6;20
Cabro (chivo) asado;143;27.1;0;3
Conejo asado;197;29.1;0;8.1
Tocineta frita;468;33.9;1.7;35.1
Chicharrón de paquete;544;61.3;0;31.3
Jamón de cerdo;163;16.6;3.8;8.6
Salchicha;278;9.8;4.9;24.3
Chorizo español, curado;455;24.1;1.9;38.3
Salami;336;21.9;2.4;25.9
Mortadela;311;16.4;3;25.4
Huevo cocido;155;12.6;1.1;10.6
Huevo frito;196;13.6;0.8;14.8
Huevos revueltos;149;10;1.6;11
Omelette;154;10.6;0.6;11.7
Clara de huevo;52;10.9;0.7;0.2
Atún en agua, escurrido;86;19.4;0;1
Atún en aceite, escurrido;198;29.1;0;8.2
Sardinas en aceite, escurridas;208;24.6;0;11.4
Sardinas en salsa de tomate;185;20.9;0.5;10.4
Salmón al horno;206;22.1;0;12.3
Tilapia (mojarra) al horno;128;26.1;0;2.6
Trucha al horno;168;23.8;0;7.4
Bagre al horno;144;18.4;0;7.2
Camarones cocidos;99;24;0.2;0.3
Calamares fritos;175;17.9;7.8;7.5
Leche entera;61;3.1;4.8;3.2
Leche semidescremada;50;3.3;4.8;2
Leche descremada;34;3.4;5;0.1
Leche baja en grasa (1 %);42;3.4;5;1
Leche entera en polvo;496;26.3;38.4;26.7
Leche condensada;321;7.9;54.4;8.7
Leche achocolatada;76;3;12.1;1.9
Bebida de soya;54;3.3;6.3;1.8
Yogur natural entero;61;3.5;4.7;3.2
Yogur natural descremado;56;5.7;7.7;0.2
Yogur con fruta;99;4;18.6;1.1
Yogur griego natural sin grasa;59;10.2;3.6;0.4
Queso fresco (campesino);299;18.1;3;23.8
Queso blanco;310;20.4;2.5;24.3
Queso mozzarella;300;22.2;2.2;22.4
Queso cheddar;404;22.9;3.1;33.3
Queso parmesano rallado;420;28.4;13.9;27.8
Queso crema;350;6.2;5.5;34.4
Crema agria;198;2.4;4.6;19.4
Crema de leche para batir;340;2.8;2.7;36.1
Mantequilla;717;0.8;0.1;81.1
Margarina;719;0.9;0.9;80.5
Arequipe (dulce de leche);315;6.8;55.4;7.3
Banano;89;1.1;22.8;0.3
Manzana con cáscara;52;0.3;13.8;0.2
Naranja;47;0.9;11.8;0.1
Mandarina;53;0.8;13.3;0.3
Mango;60;0.8;15;0.4
Piña;50;0.5;13.1;0.1
Papaya;43;0.5;10.8;0.3
Fresas;32;0.7;7.7;0.3
Arándanos;57;0.7;14.5;0.3
Uvas;69;0.7;18.1;0.2
Sandía (patilla);30;0.6;7.5;0.1
Melón;34;0.8;8.2;0.2
Pera;57;0.4;15.2;0.1
Ciruela;46;0.7;11.4;0.3
Kiwi;61;1.1;14.7;0.5
Guayaba;68;2.5;14.3;0.9
Maracuyá (pulpa con semillas);97;2.2;23.4;0.7
Guanábana;66;1;16.8;0.3
Chirimoya;75;1.6;17.7;0.7
Feijoa;61;0.7;15.2;0.4
Lulo (pulpa);25;0.4;5.9;0.2
Níspero (zapote chico);83;0.4;20;1.1
Limón;29;1.1;9.3;0.3
Cerezas;63;1.1;16;0.2
Higos (brevas);74;0.8;19.2;0.3
Aguacate;160;2;8.5;14.7
Coco fresco;354;3.3;15.2;33.5
Uvas pasas;299;3.1;79.2;0.5
Ciruelas pasas;240;2.2;63.9;0.4
Tomate;18;0.9;3.9;0.2
Cebolla cabezona;40;1.1;9.3;0.1
Zanahoria cruda;41;0.9;9.6;0.2
Zanahoria cocida;35;0.8;8.2;0.2
Lechuga;15;1.4;2.9;0.1
Brócoli cocido;35;2.4;7.2;0.4
Coliflor cocida;23;1.8;4.1;0.5
Espinaca cruda;23;2.9;3.6;0.4
Pepino cohombro;15;0.7;3.6;0.1
Repollo crudo;25;1.3;5.8;0.1
Pimentón rojo;31;1;6;0.3
Habichuelas cocidas;35;1.9;7.9;0.3
Remolacha cocida;44;1.7;10;0.2
Champiñones crudos;22;3.1;3.3;0.3
Apio;16;0.7;3;0.2
Calabacín cocido;15;1.1;2.7;0.4
Ahuyama cocida;37;0.9;8.8;0.3
Espárragos cocidos;22;2.4;4.1;0.2
Ajo;149;6.4;33.1;0.5
Maní tostado con sal;587;24.4;21.3;49.7
Mantequilla de maní;598;22.2;22.3;51.4
Almendras;579;21.1;21.6;49.9
Nueces;654;15.2;13.7;65.2
Marañón (merey) tostado con sal;574;15.3;32.7;46.4
Pistachos tostados con sal;569;21.1;27.6;45.8
Semillas de chía;486;16.5;42.1;30.7
Semillas de linaza;534;18.3;28.9;42.2
Semillas de girasol;584;20.8;20;51.5
Aceite de oliva;884;0;0;100
Aceite vegetal (soya);884;0;0;100
Mayonesa;680;1;0.6;74.8
Salsa de tomate (ketchup);101;1;27.4;0.1
Mostaza;60;3.7;5.8;3.3
Salsa de soya;53;8.1;4.9;0.6
Hummus;177;4.9;20.1;8.6
Azúcar blanca;387;0;100;0
Miel de abejas;304;0.3;82.4;0
Mermelada;278;0.4;68.9;0.1
Chocolate de leche;535;7.7;59.4;29.7
Crema de avellana y chocolate;541;5.4;62.2;29.7
Helado de vainilla;207;3.5;23.6;11
Helado de chocolate;216;3.8;28.2;11
Torta de chocolate;389;3.5;52.8;20.1
Ponqué (bizcochuelo);290;5.4;61;2.7
Dona glaseada;421;6.1;47.9;22.7
Gelatina preparada;62;1.2;14.2;0
Barra de granola;471;10.1;64.4;19.8
Pizza de queso;266;11.4;33.3;9.7
Hamburguesa sencilla con verduras;254;11.7;24.8;12.2
Perro caliente sencillo;247;10.6;18.4;14.8
Burrito de fríjoles y queso;205;7.3;31.2;6
Lasaña de carne;185;10.8;11.4;10.7
Arroz frito sin carne;174;4;32.8;3
Gaseosa cola;42;0;10.4;0.2
Gaseosa cola sin azúcar;1;0.1;0.1;0
Jugo de naranja;45;0.7;10.4;0.2
Café negro sin azúcar;1;0.1;0;0
Cerveza;43;0.5;3.5;0
Vino tinto;85;0.1;2.6;0
Whisky, ron o vodka (43 % de alcohol);250;0;0.1;0
Bebida energizante;43;0.5;10.2;0
Proteína de suero en polvo (whey);352;78.1;6.2;1.6
"""

/** Platos de "Caracterización y composición nutricional de 18 preparaciones tradicionales", del ICBF. */
private const val DEL_ICBF = """
Chicharrón de pirarucú;212;22;7.9;10.3
Ajiaco santafereño;69;6.4;9.1;0.8
Mazamorra chiquita;105;9.8;5.1;5
Bandeja paisa;198;11.7;13;11
Cuy asado;178;24.4;2.5;7.8
Mute santandereano;101;8.1;3.5;6.1
Lechona tolimense;224;21.8;7.3;12
Tamal tolimense;108;5.7;12.7;3.8
Viudo de bocachico;117;13.2;6.7;4.1
Arroz atollado;109;10.1;7.5;4.3
Sancocho de gallina;113;16.4;2.9;4
Friche de chivo;238;29.7;0.8;12.9
Mote de queso;89;5.4;8;3.9
Rondón;126;8.2;18.5;2.1
Arroz clavado;179;6.4;25.9;5.5
Sancocho de bagre;125;16.9;0.1;6.3
"""

/** De la "Tabla de composición de alimentos colombianos" de 2018, del ICBF. */
private const val DE_LA_TCAC = """
Almojábana bogotana;285;13;30.6;12.3
Almojábana vallecaucana;341;17.5;34.6;14.7
Pandebono;357;15.8;50.7;10.1
Pan de yuca (pandeyuca);355;15.8;45.5;12.2
Pan de queso;367;10.4;33.5;20.8
Pan de leche;281;8.6;49.7;4.8
Pan de sal;340;11.1;59.3;6.4
Pan de dulce;328;8.9;63.1;4.3
Pan francés;308;10.1;61.1;2.1
Mogolla integral;310;7.2;66.1;1.9
Mojicón;310;9.3;63.7;1.9
Mantecada;405;7.9;38.7;24.2
Roscón relleno de arequipe;349;6.2;66.1;6.6
Roscón relleno de bocadillo;345;7.9;62.9;6.8
Rosquitas de maíz y cuajada;388;18.6;38.9;17.6
Tostadas o calados;398;10;72.3;6.8
Galletas cucas;390;7.6;83.2;3
Arepa de maíz asada, sin sal;162;4.1;36.3;0
Arepa de maíz con queso, asada;211;4.8;29;8.4
Arepa de maíz frita;325;3.4;32.1;20.3
Envuelto de mazorca;186;4.8;23.5;7.9
Envuelto de plátano maduro;158;1.6;37.6;0.1
Envuelto de yuca;141;0.6;34.3;0.1
Bollo limpio;178;3.3;29.1;4.8
Carimañola con queso;295;5.8;28.6;17.4
Empanada de pipián, frita;396;4.7;34.6;26.3
Maíz mute cocido;98;2.5;21;0.5
Papa criolla cocida con cáscara;85;1.4;18.1;0
Papa pastusa cocida sin cáscara;96;2;20.9;0.1
Papa sabanera cocida sin cáscara;98;2.1;21.4;0.1
Yuca cocida;157;0.7;36.6;0.2
Yuca frita o dorada;231;0.9;43.6;5.1
Arracacha amarilla cruda;111;0.9;26.3;0.1
Plátano maduro cocido;130;0.8;30.1;0.2
Plátano verde cocido;133;0.9;30.6;0.3
Guatila cruda;27;0.8;5.2;0
Fríjol verde cocido;147;9.3;25.5;0.4
Banano bocadillo;125;1.2;28.9;0.1
Curuba;38;0.6;8.5;0.1
Chontaduro;358;6.3;19;25.7
Granadilla;95;2.1;14.9;1.6
Guama;59;0.9;13.1;0.1
Gulupa;74;0.9;17.2;0.1
Mamoncillo;90;1;21;0.2
Mangostino;75;0.8;16.8;0.1
Mora de Castilla;74;1;14.6;0.1
Papayuela;27;0.7;5.1;0.1
Pitahaya amarilla;63;0.4;13.6;0.1
Pitahaya roja;56;0.5;11.6;0.1
Tomate de árbol;55;2;10.2;0.2
Uchuva;77;1.5;14.2;0.5
Zapote;59;1.1;11.7;0
Butifarra;256;15.2;3.3;20.2
Chorizo de cerdo y res, crudo;321;24.1;4;23.1
Chorizo de pollo, crudo;217;31.3;0.1;10.2
Salchichón cervecero;243;15.3;0.7;19.9
Salchichón tradicional;243;15.5;0.5;19.9
Chicharrón (tocino frito);599;20.8;2.8;56.1
Chunchullo de res dorado;341;24.5;1.7;26.2
Churrasco de res asado;175;33.2;0.4;4.5
Sobrebarriga de res cocida;331;24.2;0;26
Cuajada;207;15.2;2;15.4
Queso campesino;301;17.5;0.3;25.5
Queso costeño;303;17.5;0.9;25.5
Queso doble crema;286;23.4;5.9;18.7
Suero costeño;83;11;6.4;1.5
Kumis con azúcar;88;2.9;13.5;2.5
Yogur para beber con azúcar;81;2.9;11.2;2.8
Panela;364;0.6;90.2;0.1
Bocadillo de guayaba;332;0.4;79.6;0.5
Bocadillo veleño;318;0.3;79;0.1
Arroz con leche;89;3.3;15.5;1.5
Chocolate de mesa con azúcar, en pastilla;466;3.6;75.5;16.6
Chocolate de mesa con panela, en bolas;419;4.2;77.5;10.2
Chocolate caliente, mitad agua y mitad leche;89;3.4;10.3;3.6
Cocadas con panela;417;1.6;82.4;8.2
Gelatina de pata;324;7.4;73.5;0
Manjar blanco;330;6.1;75.7;0.3
Panelitas de leche;361;2.9;83.3;1.8
Agua de coco;14;0.3;3.2;0
Chicha de maíz;78;0.6;12;0
"""

/** Los alimentos que trae la app, por nombre. Cambiar uno no altera lo ya registrado: cada comida guarda sus valores. */
val ALIMENTOS_INCLUIDOS: List<Alimento> by lazy {
    (DE_USDA + DEL_ICBF + DE_LA_TCAC).lines().filter { it.isNotBlank() }.map { linea ->
        val datos = linea.split(';')
        val (kcal, proteina, carbohidratos, grasa) = datos.drop(1).map { (it.toDouble() * 100).roundToInt() }
        Alimento(nombre = datos[0], por100 = Nutrientes(kcal, proteina, carbohidratos, grasa))
    }.sortedBy { it.nombre.sinTildes() }
}
