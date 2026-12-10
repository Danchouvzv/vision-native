package com.visionnative.glasses

import android.graphics.Bitmap
import android.graphics.Canvas
import android.test.InstrumentationTestCase
import android.view.View
import com.visionnative.glasses.geometry.*

/** Real Android Canvas pixel checks. Compile here; execute only with connectedDebugAndroidTest. */
@Suppress("DEPRECATION")
class GeometryCanvasTest:InstrumentationTestCase() {
    private fun draw(scene:GeometryScene?):Bitmap {
        var result:Bitmap?=null
        instrumentation.runOnMainSync {
            val view=GeometryDiagramView(instrumentation.targetContext)
            view.setScene(scene)
            view.measure(View.MeasureSpec.makeMeasureSpec(640,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY))
            view.layout(0,0,640,360)
            result=Bitmap.createBitmap(640,360,Bitmap.Config.ARGB_8888).also{view.draw(Canvas(it))}
        }
        return result!!
    }
    private fun lit(image:Bitmap):Int { var n=0;for(y in 0 until image.height)for(x in 0 until image.width)if((image.getPixel(x,y) ushr 8 and 255)>100)n++;return n }
    fun testCoreFiguresHaveVisibleNativeStrokes(){
        for(scene in listOf(GeometryExamples.triangle(),GeometryExamples.prism(),GeometryExamples.pyramid(),GeometryExamples.cylinder())) {
            val image=draw(scene);try{assertTrue("No visible Canvas strokes for ${scene.description}",lit(image)>150)}finally{image.recycle()}
        }
    }
    fun testHiddenEdgeHasRealDashGaps(){
        fun scene(kind:String)=GeometryScene(100.0,100.0,"2d",true,"Dash fixture",listOf(GeometryObject.Point("A",20.0,50.0),GeometryObject.Point("B",80.0,50.0),GeometryObject.Edge("AB",kind,"A","B")))
        val solid=draw(scene("segment"));val dashed=draw(scene("hidden_edge"))
        try { val a=lit(solid);val b=lit(dashed);assertTrue(b>20);assertTrue("Hidden edge should contain gaps",b<a*.9) }finally{solid.recycle();dashed.recycle()}
    }
    fun testStereometryWithoutDimensionsHasNativeStrokes(){
        for(kind in listOf("rectangular_prism","regular_pyramid","cylinder")){
            val params=if(kind=="regular_pyramid")listOf("sides" to "4")else emptyList()
            val image=draw(GeometryRequests.resolve(kind,params,"ru").scene)
            try{assertTrue("Missing schematic strokes for $kind",lit(image)>150)}finally{image.recycle()}
        }
    }
    fun testEmptyDiagramHasReadableFallback(){val viewResult:Bitmap=draw(null);try{assertTrue(lit(viewResult)>0)}finally{viewResult.recycle()}}
}
