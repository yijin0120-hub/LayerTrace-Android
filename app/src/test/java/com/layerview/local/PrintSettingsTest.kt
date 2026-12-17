// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.File
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class PrintSettingsTest {
    private val code="M104 S210\nM140 S55\nG0 X0 Y0 Z.2\nG1 X10 E1\n"
    private val project="""{
        "printer_model":"Bambu Lab A1", "printer_settings_id":"Bambu Lab A1 0.4 nozzle",
        "initial_layer_print_height":0.21, "layer_height":"0.16",
        "filament_type":["PLA","PETG","PLA"], "nozzle_diameter":["0.4"],
        "filament_diameter":["1.75","1.75"], "filament_density":[1.24,1.28],
        "outer_wall_line_width":"0.42", "nozzle_temperature_initial_layer":["220"],
        "hot_plate_temp_initial_layer":60, "printable_area":["-5x-2","251x-2","251x254","-5x254"],
        "unknown":{"layer_height":"100"}
    }"""
    private fun plate(id:Int,model:String,material:String="ABS")="""<plate>
        <metadata key="index" value="$id"/>
        <metadata key="printer_model_id" value="$model"/>
        <metadata key="nozzle_diameters" value="0.6"/>
        <filament type="$material"/><filament type="$material"/>
    </plate>"""

    private fun read(config:String=project,plates:String="",selected:Int=0,first:String=code):Trace {
        val file=File.createTempFile("settings",".3mf")
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                fun entry(name:String,contents:String) {
                    zip.putNextEntry(ZipEntry("Metadata/$name"))
                    zip.write(contents.toByteArray())
                    zip.closeEntry()
                }
                entry("plate_12.gcode",code)
                entry("plate_3.gcode",first)
                entry("PROJECT_SETTINGS.config",config)
                entry("slice_info.config","<config>$plates</config>")
            }
            return readDocument(file,file.name,selected,sliceOnly=true).preview as Trace
        } finally { file.delete() }
    }

    @Test fun animationAndPathsShareTheFilePlateOrDefaultWithoutChangingTheCamera() {
        val fallback=read(config="{}")
        val preset=read()
        val custom=read(first="; bed_shape = 0x0,280x0,280x210,0x210\n"+code)
        val camera=PrintCamera(900,600,-24f,35f,1f,0f,0f)
        val scale=camera.parameters(fallback,0.0)[3]
        for((trace,plate) in listOf(fallback to PreviewPlate(250f,250f),preset to PreviewPlate(256f,256f),
            custom to PreviewPlate(280f,210f))) {
            assertEquals(plate,trace.settings.previewPlate)
            val params=camera.parameters(trace,0.0)
            assertEquals(scale,params[3],.001f)
            assertEquals(plate.width,2*params[11],.001f)
            assertEquals(plate.depth,2*params[12],.001f)
            assertEquals(camera.parameters(fallback,0.0)[14],params[14],.001f)
        }
        assertNull(fallback.settings.area)
    }

    @Test fun projectFillsGapsWithoutOverwritingCommandsOrGcode() {
        val trace=read(first="; layer_height = 0.18\n; first_layer_temperature = 215\n"+code)
        val info=trace.info
        assertEquals("0.18",info["layer_height"])
        assertEquals("0.21",info["first_layer_height"])
        assertEquals("0.42",info["outer_wall_line_width"])
        assertEquals("210",info["nozzle_temp"])
        assertEquals("215",info["nozzle_temperature_initial_layer"])
        assertEquals("55",info["bed_temp"])
        assertEquals("60",info["hot_plate_temp_initial_layer"])
        assertEquals("PLA · PETG",info["filament_type"])
        assertEquals("1.24; 1.28",info["filament_density"])
        assertEquals("1.75",info["filament_diameter"])
        assertEquals(256.0 to 256.0,trace.settings.area)
        assertEquals(R.string.source_project,trace.settings.source)
        assertEquals("Bambu Lab A1",trace.settings.target)
        assertNull(info["unknown"])
    }

    @Test fun choosePlateByFileNumberAndKeepConfigurationLocal() {
        val xml=plate(12,"C12","TPU")+plate(3,"N2S")
        val a=read(plates=xml)
        val b=read(plates=xml,selected=1)
        assertEquals("Bambu Lab A1",a.settings.target)
        assertEquals(R.string.source_plate,a.settings.source)
        assertEquals("0.6",a.info["nozzle_diameter"])
        assertEquals("ABS",a.info["filament_type"])
        assertEquals("0.42",a.info["outer_wall_line_width"])
        assertEquals("Bambu Lab P1S",b.settings.target)
        assertEquals("TPU",b.info["filament_type"])
        assertTrue(b.settings.ignoredProject)
        assertNull(b.info["layer_height"])
        assertNull(b.info["printer_settings_id"])
        assertNull(b.settings.area)
        val rows=compareSlices(a,b,Locale.US).associateBy { it.label }
        assertTrue(rows.getValue(R.string.device_target).changed)
        assertEquals("0.42 mm",rows.getValue(R.string.outer_width).a)
        assertNull(rows.getValue(R.string.outer_width).b)
    }

    @Test fun inconsistentEvidenceDoesNotMatchAPrinter() {
        val trace=read(plates=plate(3,"N2S"),first="; printer_model = Bambu Lab P1S\n"+code)
        assertTrue(trace.settings.conflict)
        assertNull(trace.settings.target)
        assertNull(trace.settings.printer)
        assertNull(trace.info["outer_wall_line_width"])
        val preset=readTrace(("; printer_settings_id = Original Prusa MK4S 0.4 nozzle\n"+code).byteInputStream())
        assertEquals("MK4S",preset.settings.printer?.model)
        assertEquals(R.string.source_code,preset.settings.source)
    }

    @Test fun badOptionalDataAndAmbiguousPlateDoNotBreakGeometry() {
        val bad=plate(3,"N2S")+plate(3,"C12")
        for (text in listOf("{bad","[]","""{"printer_model":"A1"} trailing""",
            """{"layer_height":0.2,"layer_height":0.5}"""," ".repeat(2097153))) {
            val trace=read(text,bad)
            assertEquals(1,trace.count)
            assertNull(trace.settings.target)
            assertNull(trace.info["layer_height"])
        }
        assertEquals("Bambu Lab A1",read(plates="<!DOCTYPE bad>"+plate(3,"C12")).settings.target)
        assertEquals("Bambu Lab A1",read(plates="<other>"+plate(3,"C12")+"</other>").settings.target)
    }

    @Test fun unslicedAssemblyShowsOnlyProjectPresets() {
        val dir=System.getenv("LAYERTRACE_SAMPLES").orEmpty()
        assumeTrue(dir.isNotBlank())
        val file=File(dir,"Organizer_drawers.3mf")
        assumeTrue(file.isFile)
        val doc=readDocument(file,file.name)
        assertEquals(4,(doc.preview as Mesh).parts)
        val profile=requireNotNull(doc.project)
        assertEquals("Bambu Lab A1",profile.target)
        assertEquals("0.16",profile.values["layer_height"])
        assertEquals("PLA",profile.values["filament_type"])
        assertEquals(256.0 to 256.0,profile.area)
        assertNull(profile.values["nozzle_temp"])
    }
}
