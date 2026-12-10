package com.sandos.app

import com.sandos.app.data.MenuItem
import com.sandos.app.data.ModifierGroup
import com.sandos.app.data.ModifierOption
import com.sandos.app.data.SandosJson
import kotlinx.serialization.DeserializationStrategy

fun fixtureText(name: String): String =
    requireNotNull(object {}.javaClass.classLoader!!.getResourceAsStream(name)) { "missing fixture $name" }
        .bufferedReader(Charsets.UTF_8).use { it.readText() }

fun <T> fixture(name: String, serializer: DeserializationStrategy<T>): T =
    SandosJson.decodeFromString(serializer, fixtureText(name))

fun dish(
    id: Int,
    price: Double = 100.0,
    name: String = "Dish $id",
    veg: Boolean = true,
    groups: List<ModifierGroup> = emptyList(),
    stock: Int? = null,
    available: Boolean = true,
) = MenuItem(id = id, name = name, price = price, isVeg = veg, modifierGroups = groups, stockCount = stock, isAvailable = available)

val spiceGroup = ModifierGroup(
    id = 1, name = "Spice Level", isRequired = true, maxSelect = 1,
    options = listOf(ModifierOption(11, "Mild"), ModifierOption(12, "Spicy")),
)
val addOnGroup = ModifierGroup(
    id = 2, name = "Add-ons", maxSelect = 2,
    options = listOf(ModifierOption(21, "Cheese", 30.0), ModifierOption(22, "Egg", 20.0), ModifierOption(23, "Dip", 15.0)),
)
