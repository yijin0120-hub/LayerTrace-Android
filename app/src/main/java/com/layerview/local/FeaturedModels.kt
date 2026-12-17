// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

private const val NASA="nasa/NASA-3D-Resources/11ebb4ee043715aefbba6aeec8a61746fad67fa7/3D Printing"
internal const val NASA_TERMS="https://www.nasa.gov/nasa-brand-center/images-and-media/"

internal class FeaturedModel(val title:Int,val poster:Int,slug:String,path:String,
                             val bytes:Long,blob:String,val hash:String) {
    val api="https://api.github.com/repos/nasa/NASA-3D-Resources/git/blobs/$blob"
    val source="https://science.nasa.gov/3d-resources/$slug/"
    val link=requireNotNull(GitHubPrint.parse("https://raw.githubusercontent.com/$NASA/$path".replace(" ","%20")))
}

internal val featuredModels=listOf(
    FeaturedModel(R.string.web_galileo,R.drawable.web_galileo,"galileo-2",
        "Galileo/Galileo.stl",873734,
        "11e340269c6411a21ae98f9d6fb8750ba34395be",
        "b7c3460236a1dd99457e08b0e0b297ed6e30e3a627551c7687ecbdb26457a1d7"),
    FeaturedModel(R.string.web_bennu,R.drawable.web_bennu,"asteroid-101955-bennu",
        "Asteroid 101955 Bennu/Asteroid 101955 Bennu.stl",2457684,
        "ff4aab9bcf602ed1c2423c1c2aaa6c333fa918dd",
        "b73419a201cc41cf855197c4b1ffd263b961fa2535b0bf138705c6ec22acc187"),
    FeaturedModel(R.string.web_landsat,R.drawable.web_landsat,"landsat-9",
        "Landsat 9/Landsat 9.stl",1346584,
        "01b1a4654d4413a57759936b8231ca27ea326a96",
        "134c87053e4ee875732652efa432924bcff1aec310c5b408a059cbbcc28760ad"),
    FeaturedModel(R.string.web_wrench,R.drawable.web_wrench,"wrench-2",
        "International Space Station Tools/wrench.stl",728284,
        "cb142263c4aaab5fce6dc1e0087c3e5e907c0fb9",
        "2791ee75ee191ade5dfe8f7f498f0b6c150062da05b1c56f99944f97d2a32537"),
    FeaturedModel(R.string.web_terrain,R.drawable.web_terrain,"curiosity-landing-site",
        "Curiosity Landing Site/Curiosity Landing Site.stl",2756784,
        "74bc0bbbc9d0d8c9c86e4f7767693d45795498d9",
        "e642fb57fc7b1f8c7fd0925a8c424061179352e9ea7f66152dcc0c57de0510ed")
)
