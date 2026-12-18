package com.visionnative.glasses.geometry

/** Topology only, never a measurement or a solution. No example dimensions or inferred vertex labels. */
object SolidSchematics {
    val supported=setOf("cube","rectangular_prism","right_triangular_prism","rhombus_prism","regular_pyramid","cylinder","cone","sphere","prism","triangular_prism","pyramid","conical_frustum","truncated_pyramid")
    fun build(template:String,parameters:List<Pair<String,String>>,language:String):Construction {
        if(template !in supported)throw ConstructionError("UNSUPPORTED_SCHEMATIC")
        if(parameters.map{it.first}.distinct().size!=parameters.size)throw ConstructionError("DUPLICATE_PARAMETER")
        val params=parameters.toMap()
        for(name in listOf("length","width","height","edge","base_side","radius","lateral_edge","apothem","r","h","a","b","c")){
            val raw=params[name]?.takeIf{it.isNotBlank()} ?: continue
            val value=ExactValue.parse(raw) ?: throw ConstructionError("VALUE:$name")
            if(value<=0)throw ConstructionError("NOT_POSITIVE:$name")
        }
        fun names(key:String,count:Int):List<String?> {
            val raw=params[key]?.trim().orEmpty()
            if(raw.isEmpty())return List(count){null}
            val parts=if(raw.contains(',')||raw.contains(' '))raw.split(',', ' ').filter{it.isNotBlank()} else Regex("[A-Za-z][0-9]*").findAll(raw).map{it.value}.toList()
            if(parts.size!=count||parts.distinct().size!=count||parts.any{!it.matches(Regex("[A-Za-z][A-Za-z0-9]{0,5}"))})throw ConstructionError("VERTICES")
            return parts
        }
        val objects=mutableListOf<GeometryObject>();val aliases=mutableMapOf<String,String>()
        fun point(id:String,x:Double,y:Double,label:String?=null){objects.add(GeometryObject.Point(id,x,y,label));if(label!=null)aliases[label]=id}
        fun edge(id:String,a:String,b:String,hidden:Boolean=false){objects.add(GeometryObject.Edge(id,if(hidden)"hidden_edge" else "segment",a,b))}
        when(template){
            "cube","rectangular_prism","rhombus_prism","right_triangular_prism","prism","triangular_prism"->{
                val n=when(template){
                    "right_triangular_prism","triangular_prism"->3
                    "prism"->params["sides"]?.let{ExactValue.parse(it)?.takeIf{n->n==3.0||n==4.0}?.toInt()} ?: throw ConstructionError("MISSING:sides")
                    else->4
                }
                val base=names("vertices",n);val top=names("top_vertices",n)
                val xy=if(n==3)listOf(18.0 to 85.0,82.0 to 85.0,58.0 to 63.0) else listOf(15.0 to 85.0,68.0 to 85.0,88.0 to 63.0,35.0 to 63.0)
                xy.forEachIndexed{i,(x,y)->point("B$i",x,y,base[i]);point("T$i",x,y-45,top[i])}
                repeat(n){i->val j=(i+1)%n;edge("base$i","B$i","B$j",if(n==3)i==2 else i>=2);edge("top$i","T$i","T$j");edge("side$i","B$i","T$i",i==n-1)}
            }
            "regular_pyramid","pyramid"->{
                val n=params["sides"]?.let{ExactValue.parse(it)?.takeIf{n->n==3.0||n==4.0}?.toInt()} ?: throw ConstructionError("MISSING:sides")
                val labels=names("vertices",n)
                val xy=if(n==3)listOf(15.0 to 85.0,85.0 to 85.0,55.0 to 60.0) else listOf(12.0 to 85.0,68.0 to 85.0,88.0 to 63.0,32.0 to 63.0)
                val apex=params["apex"]?.takeIf{it.matches(Regex("[A-Za-z][A-Za-z0-9]{0,5}"))}
                point("tip",50.0,12.0,apex)
                xy.forEachIndexed{i,(x,y)->point("B$i",x,y,labels[i])}
                repeat(n){i->edge("base$i","B$i","B${(i+1)%n}",if(n==3)i==2 else i>=2);edge("side$i","tip","B$i",i==n-1)}
            }
            "truncated_pyramid"->{
                // Lower base as in the pyramid schematic, upper base cut at 55 % of the way to the (undrawn) apex.
                val n=params["sides"]?.let{ExactValue.parse(it)?.takeIf{n->n==3.0||n==4.0}?.toInt()} ?: throw ConstructionError("MISSING:sides")
                val base=names("vertices",n);val top=names("top_vertices",n)
                val xy=if(n==3)listOf(15.0 to 85.0,85.0 to 85.0,55.0 to 60.0) else listOf(12.0 to 85.0,68.0 to 85.0,88.0 to 63.0,32.0 to 63.0)
                val back=if(n==3)2 else 3
                xy.forEachIndexed{i,(x,y)->point("B$i",x,y,base[i]);point("T$i",x+(50.0-x)*0.55,y+(12.0-y)*0.55,top[i])}
                repeat(n){i->val j=(i+1)%n;edge("base$i","B$i","B$j",i==back||j==back);edge("top$i","T$i","T$j");edge("side$i","B$i","T$i",i==back)}
            }
            "cylinder"->{
                point("top",50.0,22.0);point("bottom",50.0,78.0)
                point("TL",18.0,22.0);point("TR",82.0,22.0);point("BL",18.0,78.0);point("BR",82.0,78.0)
                objects.add(GeometryObject.Arc("topRing","top",32.0,10.0,0.0,360.0,false))
                objects.add(GeometryObject.Arc("frontBase","bottom",32.0,10.0,0.0,180.0,false))
                objects.add(GeometryObject.Arc("hiddenBase","bottom",32.0,10.0,180.0,180.0,true))
                edge("left","TL","BL");edge("right","TR","BR")
            }
            "conical_frustum"->{
                point("top",50.0,22.0);point("bottom",50.0,78.0)
                point("TL",30.0,22.0);point("TR",70.0,22.0);point("BL",16.0,78.0);point("BR",84.0,78.0)
                objects.add(GeometryObject.Arc("topRing","top",20.0,7.0,0.0,360.0,false))
                objects.add(GeometryObject.Arc("frontBase","bottom",34.0,11.0,0.0,180.0,false))
                objects.add(GeometryObject.Arc("hiddenBase","bottom",34.0,11.0,180.0,180.0,true))
                edge("left","TL","BL");edge("right","TR","BR")
            }
            "cone"->{
                point("tip",50.0,12.0);point("center",50.0,78.0);point("L",18.0,78.0);point("R",82.0,78.0)
                objects.add(GeometryObject.Arc("frontBase","center",32.0,10.0,0.0,180.0,false))
                objects.add(GeometryObject.Arc("hiddenBase","center",32.0,10.0,180.0,180.0,true))
                edge("left","tip","L");edge("right","tip","R")
            }
            "sphere"->{
                point("center",50.0,50.0);objects.add(GeometryObject.Circle("outline","center",35.0))
                objects.add(GeometryObject.Arc("frontEquator","center",35.0,10.0,0.0,180.0,false))
                objects.add(GeometryObject.Arc("hiddenEquator","center",35.0,10.0,180.0,180.0,true))
            }
        }
        // "midpoints": "K:AC" — a named midpoint between two labelled vertices (topology only, no measurement).
        params["midpoints"]?.takeIf{it.isNotBlank()}?.split(',',';')?.map{it.trim()}?.filter{it.isNotEmpty()}?.take(4)?.forEach{item->
            val parts=item.split(':','=').map{it.trim()}
            val ends=if(parts.size==2)Regex("[A-Za-z][0-9]*").findAll(parts[1]).map{it.value}.toList() else emptyList()
            if(parts.size!=2||ends.size!=2||!parts[0].matches(Regex("[A-Za-z][A-Za-z0-9]{0,5}"))||aliases.containsKey(parts[0]))throw ConstructionError("MIDPOINTS")
            val pts=objects.filterIsInstance<GeometryObject.Point>()
            val a=pts.firstOrNull{it.label==ends[0]} ?: throw ConstructionError("MIDPOINTS");val b=pts.firstOrNull{it.label==ends[1]} ?: throw ConstructionError("MIDPOINTS")
            point("mid_${parts[0]}",(a.x+b.x)/2,(a.y+b.y)/2,parts[0])
        }
        val note=when(language){"ru"->"СХЕМА БЕЗ МАСШТАБА: размеров недостаточно. Длины и углы по рисунку не определяются."
            "kk"->"МАСШТАБСЫЗ СЫЗБА: өлшемдер жеткіліксіз. Сызбадан ұзындық пен бұрышты анықтамаңыз."
            else->"NOT TO SCALE: dimensions incomplete. Do not measure lengths or angles from this schematic."}
        val labels=objects.filterIsInstance<GeometryObject.Point>().associate{it.id to it.label}
        for(e in objects.filterIsInstance<GeometryObject.Edge>()){
            val a=labels[e.from];val b=labels[e.to]
            if(a!=null&&b!=null)listOf("$a$b","$b$a","${a}_$b","${b}_$a").forEach{aliases[it]=e.id}
        }
        val scene=GeometryValidation.validate(GeometryScene(100.0,100.0,"oblique",true,note,objects))
        return Construction(template,scene,DrawSteps.auto(scene,language),emptyMap(),aliases,listOf(note))
    }
}

object GeometryRequests {
    /** Missing dimensions may yield topology, but inconsistent givens must never become a plausible-looking solid. */
    val schematicOnly=setOf("prism","triangular_prism","pyramid","conical_frustum","truncated_pyramid")
    fun resolve(template:String,parameters:List<Pair<String,String>>,language:String):Construction {
        if(template in schematicOnly)return SolidSchematics.build(template,parameters,language)
        return try{GeometryConstructions.build(template,parameters,language)}catch(e:ConstructionError){
            // A known solid with missing dimensions still gets its topology (never invented measurements).
            val fallback=mapOf("cone_frustum" to "conical_frustum","regular_prism" to "prism","regular_frustum" to "truncated_pyramid")[template] ?: template
            if(!e.reason.startsWith("MISSING:")||fallback !in SolidSchematics.supported)throw e
            SolidSchematics.build(fallback,parameters,language)
        }
    }
}
