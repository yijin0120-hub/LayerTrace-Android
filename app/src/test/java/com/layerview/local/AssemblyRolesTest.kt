// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.File
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class AssemblyRolesTest {
    // The same source triangle is a real part and a cutter. A large third
    // mesh would obscure the scene if its modifier role were ignored.
    private val roles="""<config><object id="3">
        <part id="1" subtype="normal_part"><metadata key="name" value="Connector"/></part>
        <part id="1" subtype="negative_part"/>
        <part id="2" subtype="modifier_part"/>
        </object></config>"""

    private fun assembly(config:String?=roles,project:String?=null):Mesh {
        val file=File.createTempFile("assembly",".3mf")
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                fun entry(name:String,text:String) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(text.toByteArray())
                }
                entry("3D/3dmodel.model","""<model xmlns:p="http://schemas.microsoft.com/3dmanufacturing/production/2015/06">
                    <object id="3"><components>
                    <component objectid="1" p:path="/3D/parts.model"/>
                    <component objectid="1" p:path="/3D/parts.model" transform="1 0 0 0 1 0 0 0 1 30 0 0"/>
                    <component objectid="2" p:path="/3D/parts.model"/>
                    </components></object>
                    <build><item objectid="3"/><item objectid="3" transform="1 0 0 0 1 0 0 0 1 0 5 0"/></build>
                    </model>""")
                fun part(id:Int,span:Int)="""<object id="$id" type="model"><mesh>
                    <vertices><vertex x="0" y="0" z="0"/><vertex x="$span" y="0" z="0"/>
                    <vertex x="0" y="$span" z="0"/></vertices>
                    <triangles><triangle v1="0" v2="1" v3="2"/></triangles></mesh></object>"""
                entry("3D/parts.model","<model>"+part(1,10)+part(2,300)+"</model>")
                if(config!=null) entry("Metadata/model_settings.config",config)
                if(project!=null) entry("Metadata/project_settings.config",project)
            }
            return readDocument(file,file.name).preview as Mesh
        } finally { file.delete() }
    }

    @Test fun occurrenceRolesApplyToEachBuildInstanceWithoutHidingTheSharedConnector() {
        val mesh=assembly()
        assertEquals(listOf("1","1"),mesh.instances.map { it.objectId })
        assertEquals(listOf("Connector","Connector"),mesh.instances.map { it.name })
        assertEquals(2,mesh.faces)
        assertTrue(mesh.hiddenHelpers && mesh.hasNegativeParts)
        assertArrayEquals(floatArrayOf(10f,15f,0f),mesh.bounds.high,.001f)
        assertEquals(-1,mesh.pick(floatArrayOf(31f,5f,-1f),floatArrayOf(0f,-1f,0f)))
        assertEquals(0,mesh.pick(floatArrayOf(1f,5f,-1f),floatArrayOf(0f,-1f,0f)))
    }

    @Test fun missingCorruptOrMismatchedHintsCannotHideRealParts() {
        for(config in listOf(null,"<config>",roles.replace("id=\"2\"","id=\"7\""),
            roles.replace("id=\"3\"","id=\"1\""),roles.replace("negative_part","unknown").replace("modifier_part","normal_part"))) {
            val mesh=assembly(config)
            assertFalse(mesh.hiddenHelpers)
            assertEquals(6,mesh.parts)
            assertEquals(300f,mesh.bounds.span(0),.001f)
        }
    }

    private fun checkGrid(mesh:Mesh,width:Float,depth:Float) {
        assertEquals(PreviewPlate(width,depth),mesh.plate)
        val data=mesh.glb.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val start=28+data.getInt(12)
        val grid=Extent()
        val records=(data.limit()-start)/32
        for(i in mesh.faces*3 until records) {
            val pos=start+i*28
            grid.add(data.getFloat(pos),-data.getFloat(pos+8),data.getFloat(pos+4))
        }
        assertEquals(width,grid.span(0),.001f)
        assertEquals(depth,grid.span(1),.001f)
        assertEquals(mesh.bounds.center(0),grid.center(0),.001)
        assertEquals(mesh.bounds.center(1),grid.center(1),.001)
    }

    @Test fun plateUsesExplicitDimensionsOrTheSameDefaultForStlAnd3mf() {
        checkGrid(assembly(),250f,250f)
        checkGrid(assembly(project="""{"printer_model":"Bambu Lab A1 mini"}"""),250f,250f)
        checkGrid(assembly(project="""{"printable_area":["-5x10","175x10","175x266","-5x266"]}"""),180f,256f)
        checkGrid(assembly(project="""{"bed_shape":"0x0,0x0,0x0"}"""),250f,250f)
        checkGrid(readStl(File("src/test/resources/twisted-vase.stl")),250f,250f)
    }
}
