// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.util.zip.ZipFile
import kotlin.math.abs

private const val MAX_CONFIG=2*1024*1024
private val plateFile=Regex("""(?:^|/)plate_(\d{1,6})\.(?:gcode|gco)$""",RegexOption.IGNORE_CASE)
private val modelIds=mapOf("C12" to "Bambu Lab P1S","C11" to "Bambu Lab P1P",
    "N2S" to "Bambu Lab A1","BL-P001" to "Bambu Lab X1 Carbon")
private val aliases=mapOf("initial_layer_print_height" to "first_layer_height",
    "external_perimeter_extrusion_width" to "outer_wall_line_width",
    "first_layer_temperature" to "nozzle_temperature_initial_layer",
    "first_layer_bed_temperature" to "hot_plate_temp_initial_layer","bed_shape" to "printable_area")
private val projectKeys=setOf("printer_model","printer_settings_id","layer_height","nozzle_diameter",
    "filament_type","filament_density","filament_diameter")+aliases.keys+aliases.values

private fun clean(raw:String)=raw.trim().takeIf { it.length in 1..200 && it.none(Char::isISOControl) }

private fun JsonReader.scalar():String? = when(peek()) {
    JsonToken.NUMBER,JsonToken.STRING -> clean(nextString())
    else -> { skipValue(); null }
}

// Never materialize the full preset or retain unrelated project fields.
private fun projectValues(bytes:ByteArray):Map<String,String> {
    val values=mutableMapOf<String,String>()
    JsonReader(bytes.decodeToString(throwOnInvalidSequence=true).reader()).use { reader ->
        reader.strictness=Strictness.STRICT
        reader.beginObject()
        val seen=mutableSetOf<String>()
        while(reader.hasNext()) {
            val key=reader.nextName()
            if(key !in projectKeys) { reader.skipValue(); continue }
            require(seen.add(key))
            val fields=mutableListOf<String>()
            if(reader.peek()==JsonToken.BEGIN_ARRAY) {
                reader.beginArray()
                while(reader.hasNext()) {
                    if(fields.size>=32) reader.skipValue() else reader.scalar()?.let(fields::add)
                }
                reader.endArray()
            } else reader.scalar()?.let(fields::add)
            val value=when(key) {
                "printer_model","printer_settings_id" -> fields.singleOrNull()
                "filament_type" -> fields.distinct().joinToString(" · ")
                "printable_area","bed_shape" -> fields.joinToString(",")
                else -> fields.flatMap { it.split(';',',') }.map { it.trim() }
                    .filter { it.toDoubleOrNull()?.let { n -> n>0 && n<=10000 }==true }
                    .distinct().joinToString("; ")
            }
            if(value!=null && value.length in 1..512) values[key]=value
        }
        reader.endObject()
        require(reader.peek()==JsonToken.END_DOCUMENT)
    }
    return values
}

private fun plateValues(bytes:ByteArray,index:Int):Map<String,String> {
    val path=mutableListOf<String>()
    val data=mutableMapOf<String,String>()
    val materials=linkedSetOf<String>()
    var result:Map<String,String>?=null
    parseXml(bytes,onEnd={ tag ->
        if(path.size==2 && tag=="plate" && data["index"]?.toIntOrNull()==index) {
            require(result==null)
            result=buildMap {
                data["printer_model_id"]?.let { put("printer_model",modelIds[it.uppercase()] ?: it) }
                data["nozzle_diameters"]?.split(';',',')?.map { it.trim() }
                    ?.filter { it.toDoubleOrNull()?.let { v -> v>0 && v<=10 }==true }
                    ?.distinct()?.joinToString("; ")?.takeIf { it.isNotEmpty() }?.let { put("nozzle_diameter",it) }
                if (materials.isNotEmpty()) put("filament_type",materials.joinToString(" · "))
            }
        }
        path.removeAt(path.lastIndex)
    }) { tag,attributes ->
        require(path.size<64)
        path.add(tag)
        if(path.first()!="config" || path.getOrNull(1)!="plate") return@parseXml
        if(path.size==2) { data.clear(); materials.clear() }
        if(path.size!=3) return@parseXml
        when(tag) {
            "metadata" -> {
                val key=attributes.getValue("key") ?: return@parseXml
                if(key=="index" || key=="printer_model_id" || key=="nozzle_diameters") {
                    val value=attributes.getValue("value")?.let(::clean) ?: return@parseXml
                    require(data.put(key,value)==null)
                }
            }
            "filament" -> if(materials.size<16)
                attributes.getValue("type")?.let(::clean)?.take(48)?.let(materials::add)
        }
    }
    return result.orEmpty()
}

internal fun <T> ZipFile.optionalConfig(name:String,parse:(ByteArray)->Map<String,T>):Map<String,T> {
    val entry=entries().asSequence().singleOrNull { it.name.equals("Metadata/$name.config",true) }
        ?: return emptyMap()
    if(entry.size !in 1..MAX_CONFIG.toLong()) return emptyMap()
    return try { parse(checked(entry.name,MAX_CONFIG)) }
    catch (_:Exception) { emptyMap() } // A damaged optional preset must not block a valid model.
}

internal fun ZipFile.readSettings(plate:String?):ArchiveSettings {
    val index=plate?.let { plateFile.find(it)?.groupValues?.get(1)?.toIntOrNull() }
    val selected=if(index!=null && index>0) optionalConfig("slice_info") { plateValues(it,index) } else emptyMap()
    return ArchiveSettings(optionalConfig("project_settings",::projectValues),selected)
}

private val nozzleSuffix=Regex("""(?i)\s+\d+(?:\.\d+)?\s*(?:mm\s*)?nozzle$""")
internal fun presetPrinter(value:String)=identifyPrinter(value.replace(nozzleSuffix,""))
private fun Map<String,String>.models()=listOfNotNull(get("printer_model"),get("printer_settings_id"))
    .mapNotNull(::presetPrinter).distinct()

private fun Map<String,String>.canonical():Map<String,String> = toMutableMap().apply {
    for((alias,key) in aliases) this[alias]?.let { putIfAbsent(key,it) }
}

private fun buildArea(raw:String?):Pair<Double,Double>? {
    val points=raw?.split(',', ';') ?: return null
    if(points.size !in 3..32) return null
    val coords=points.map { point ->
        val pair=point.trim().split('x','X')
        if(pair.size!=2) return null
        pair.map { it.trim().toDoubleOrNull()?.takeIf { n -> abs(n)<=100000 } ?: return null }
    }
    fun span(i:Int)=coords.maxOf { it[i] }-coords.minOf { it[i] }
    return (span(0) to span(1)).takeIf { it.first>0 && it.second>0 }
}

// Preview geometry is independent of the selected printer and fit checks.
data class PreviewPlate(val width:Float=250f, val depth:Float=250f) {
    internal val spacing=maxOf(10f,kotlin.math.ceil(maxOf(width,depth)/500f)*10f)
}

class PrintSettings internal constructor(val values:Map<String,String>,internal val printer:Printer?,
    internal val source:Int?,val conflict:Boolean,internal val ignoredProject:Boolean) {
    val target=if(conflict) null else printer?.name ?: values["printer_model"] ?: values["printer_settings_id"]
    internal val area=buildArea(values["printable_area"])
    internal val previewPlate=area?.takeIf { it.first>=.01 && it.second>=.01 }
        ?.let { PreviewPlate(it.first.toFloat(),it.second.toFloat()) } ?: PreviewPlate()
}

internal class ArchiveSettings(private val project:Map<String,String> = emptyMap(),
                               private val plate:Map<String,String> = emptyMap()) {
    fun resolve(raw:Map<String,String>):PrintSettings {
        val code=raw.canonical()
        val g=code.models()
        val p=plate.models()
        val defaults=project.models()
        // A known plate overrides unrelated project defaults. Two incompatible
        // declarations for the actual slice must never yield a device match.
        val skip=p.isNotEmpty() && defaults.any { it !in p }
        val models=(g+p+if(skip) emptyList() else defaults).distinct()
        val conflict=models.size>1 || "conflicting_models" in code
        val useProject=!skip && !conflict
        val values=buildMap {
            if(useProject) putAll(project.canonical())
            putAll(plate)
            putAll(code)
        }
        val source=when {
            conflict -> null
            g.isNotEmpty() -> R.string.source_code
            p.isNotEmpty() -> R.string.source_plate
            useProject && defaults.isNotEmpty() -> R.string.source_project
            "printer_model" in code || "printer_settings_id" in code -> R.string.source_code
            "printer_model" in plate -> R.string.source_plate
            useProject && ("printer_model" in project || "printer_settings_id" in project) -> R.string.source_project
            else -> null
        }
        return PrintSettings(values,models.singleOrNull()?.takeUnless { conflict },source,conflict,skip)
    }
}
