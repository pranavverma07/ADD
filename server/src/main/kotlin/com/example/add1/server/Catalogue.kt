package com.example.add1.server

import com.example.add1.shared.Medicine

/**
 * Sample medicines for a new database. Prices, pack sizes and what needs a prescription are close to
 * the Indian market but are demonstration data: a pharmacist must check them before any real use.
 */
val sampleCatalogue: List<Medicine> = listOf(
    otc(1, "Dolo", "650 mg", "Pain & fever", "Fever, headache and body pain", listOf("Paracetamol"), "tablet", 15, 31, maxPacks = 2),
    otc(2, "Dolo", "500 mg", "Pain & fever", "Mild fever and pain", listOf("Paracetamol"), "tablet", 15, 16, maxPacks = 2),
    otc(3, "Saridon", "", "Pain & fever", "Headache and toothache", listOf("Paracetamol", "Propyphenazone", "Caffeine"), "tablet", 10, 45, maxPacks = 2),
    otc(4, "Okacet", "10 mg", "Allergy & cold", "Sneezing, runny nose and itching", listOf("Cetirizine"), "tablet", 10, 22, maxPacks = 2),
    otc(5, "Strepsils", "", "Allergy & cold", "Sore throat", listOf("Amylmetacresol", "Dichlorobenzyl alcohol"), "lozenge", 8, 40, maxPacks = 3),
    otc(6, "Gelusil MPS", "", "Stomach", "Acidity, gas and heartburn", listOf("Aluminium hydroxide", "Magnesium hydroxide", "Simethicone"), "tablet", 15, 24, maxPacks = 3),
    otc(7, "Electral ORS", "21.8 g", "Stomach", "Dehydration from loose motions or heat", listOf("Oral rehydration salts"), "sachet", 1, 22, maxPacks = 10),
    otc(8, "Zincovit", "", "Vitamins", "Vitamin and mineral supplement", listOf("Multivitamin", "Zinc"), "tablet", 15, 110, maxPacks = 2),
    rx(9, "Augmentin 625", "Duo", "Antibiotics", "Bacterial infections", listOf("Amoxicillin", "Clavulanic acid"), "tablet", 10, 204),
    rx(10, "Azithral", "500 mg", "Antibiotics", "Bacterial infections", listOf("Azithromycin"), "tablet", 5, 132),
    rx(11, "Pan", "40 mg", "Stomach", "Acid reflux and ulcers", listOf("Pantoprazole"), "tablet", 15, 155),
    rx(12, "Montair LC", "", "Allergy & cold", "Allergic rhinitis", listOf("Montelukast", "Levocetirizine"), "tablet", 15, 270),
    rx(13, "Glycomet", "500 mg", "Diabetes", "Type 2 diabetes", listOf("Metformin"), "tablet", 20, 45),
    rx(14, "Amlong", "5 mg", "Blood pressure", "High blood pressure", listOf("Amlodipine"), "tablet", 15, 48),
)

private fun otc(
    id: Int, name: String, strength: String, category: String, uses: String,
    ingredients: List<String>, unit: String, unitsPerPack: Int, price: Int, maxPacks: Int,
) = Medicine(id, name, strength, category, uses, ingredients, unit, unitsPerPack, price, false, maxPacks, stock = 50)

private fun rx(
    id: Int, name: String, strength: String, category: String, uses: String,
    ingredients: List<String>, unit: String, unitsPerPack: Int, price: Int,
) = Medicine(id, name, strength, category, uses, ingredients, unit, unitsPerPack, price, true, maxPacks = 0, stock = 30)
