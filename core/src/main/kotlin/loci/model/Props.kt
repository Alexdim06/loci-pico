package loci.model

/** Our own 3D objects by a name the AI can choose, with the model file each one stands for. */
object Props {
    val ALL = mapOf(
        "tired traveller in an armchair" to "human_heart_right_atrium",
        "tricycle" to "human_heart_tricuspid",
        "water cannon" to "human_heart_right_ventricle",
        "fountain" to "human_heart_lungs",
        "welcome mat" to "human_heart_left_atrium",
        "bishop's hat" to "human_heart_mitral",
        "strongman" to "human_heart_left_ventricle",
        "candy cane" to "human_heart_aorta",
        "conductor with a lightning baton" to "human_heart_sa_node",
        "chef" to "photosynthesis_equation",
        "green factory" to "photosynthesis_chloroplast",
        "green mirror" to "photosynthesis_chlorophyll",
        "row of batteries" to "photosynthesis_light_reactions",
        "karate chop splitting a drop" to "photosynthesis_photolysis",
        "merry-go-round" to "photosynthesis_calvin",
        "claw machine" to "photosynthesis_rubisco",
        "leaf with tiny mouths" to "photosynthesis_stomata",
        "spiky green villain" to "how_vaccines_work_pathogen",
        "wanted poster" to "how_vaccines_work_antigen",
        "training dummy" to "how_vaccines_work_vaccine",
        "burly bouncer" to "how_vaccines_work_innate",
        "grappling hooks" to "how_vaccines_work_b_cells",
        "general and a ninja" to "how_vaccines_work_t_cells",
        "librarian" to "how_vaccines_work_memory",
        "rocket" to "how_vaccines_work_booster",
        "ring of sheep" to "how_vaccines_work_herd",
        "abacus" to "history_of_computing_abacus",
        "brass machine with gears" to "history_of_computing_analytical_engine",
        "Victorian lady" to "history_of_computing_ada",
        "paper tape machine" to "history_of_computing_turing",
        "wall of light bulbs" to "history_of_computing_eniac",
        "light switch" to "history_of_computing_transistor",
        "tiny city on a chip" to "history_of_computing_microprocessor",
        "spider web" to "history_of_computing_www",
        "hungry phone" to "history_of_computing_smartphone",
        "baby sun" to "first_ten_elements_hydrogen",
        "balloons" to "first_ten_elements_helium",
        "battery on a feather" to "first_ten_elements_lithium",
        "space telescope" to "first_ten_elements_beryllium",
        "hot oven" to "first_ten_elements_boron",
        "pencil with a diamond tip" to "first_ten_elements_carbon",
        "smoking cauldron" to "first_ten_elements_nitrogen",
        "candle" to "first_ten_elements_oxygen",
        "toothpaste tube" to "first_ten_elements_fluorine",
        "neon sign" to "first_ten_elements_neon",
        "waving hand" to "spanish_greetings_hola",
        "rooster" to "spanish_greetings_buenos_dias",
        "sun with sunglasses" to "spanish_greetings_buenas_tardes",
        "moon in a nightcap" to "spanish_greetings_buenas_noches",
        "comedian with a question mark" to "spanish_greetings_como_estas",
        "thumbs-up statue" to "spanish_greetings_muy_bien",
        "llama" to "spanish_greetings_me_llamo",
        "goose" to "spanish_greetings_mucho_gusto",
        "closing door" to "spanish_greetings_adios",
        // Made for rooms the AI builds: pressure, a chain, layers, time, a secret, attraction, melting, bursting.
        "shaken soda bottle" to "spare_soda",
        "falling dominoes" to "spare_dominoes",
        "layer cake" to "spare_layer_cake",
        "hourglass" to "spare_hourglass",
        "padlock and key" to "spare_padlock",
        "horseshoe magnet" to "spare_magnet",
        "melting ice cream" to "spare_ice_cream",
        "bucket of popping popcorn" to "spare_popcorn",
    )

    private fun letters(s: String) = s.lowercase().filter { it in 'a'..'z' }

    /** The object the AI meant: models write other dashes, quotes and spaces than ours, or name it only in the image. */
    fun find(prop: String, mnemonic: String = ""): String? =
        ALL.keys.firstOrNull { letters(it) == letters(prop) } ?: ALL.keys.filter { letters(it) in letters(mnemonic) }.maxByOrNull { it.length }

    /** The model file for an idea: the object the AI chose, or the one made for this idea in a ready-made room. */
    fun file(room: Room, c: Concept) = ALL[c.prop] ?: "${room.id}_${c.id}"
}
