'use strict';
(() => {
  const cache = new Map();
  const options = (displayMode) => ({displayMode, output:'htmlAndMathml', throwOnError:true, trust:false, strict:()=>false, maxSize:8, maxExpand:200, macros:{}});
  function equation(source, display, fallback) {
    const node=document.createElement(display ? 'div' : 'span'); node.className=display?'equation':'inline-equation';
    try {
      if(source.length>4000 || /\\(?:html[A-Za-z]*|href|url|includegraphics|def|gdef|edef|newcommand|renewcommand|let|csname|input|write|require|class|style)\b/.test(source))throw Error('unsupported');
      const key=(display?'D:':'I:')+source;
      let html=cache.get(key);
      if(html===undefined){html=katex.renderToString(source,options(display));cache.set(key,html);if(cache.size>48)cache.delete(cache.keys().next().value);}
      // The only innerHTML source is local KaTeX output with trust:false, never model HTML.
      node.innerHTML=html;
    } catch (_) {node.className='fallback';node.textContent=fallback||'Formula unavailable. Read the explanation or text answer.';}
    return node;
  }
  function mixedText(container,text){
    const expression=/\$([^$\n]+)\$|\\\(([\s\S]*?)\\\)|\\\[([\s\S]*?)\\\]/g;let last=0;let match;
    while((match=expression.exec(text))!==null){container.appendChild(document.createTextNode(text.slice(last,match.index)));container.appendChild(equation(match[1]||match[2]||match[3],!!match[3],''));last=expression.lastIndex;}
    container.appendChild(document.createTextNode(text.slice(last)));
  }
  window.visionMathRender = (payload) => {
    const root=document.getElementById('content');root.replaceChildren();
    const explanation=document.createElement('div');explanation.className='explanation';mixedText(explanation,String(payload.explanation||''));root.appendChild(explanation);
    if(payload.latex){root.appendChild(equation(String(payload.latex),true,String(payload.fallback||'')));const note=document.createElement('div');note.className='notice';note.textContent='Long formula: select FORMULA LEFT / RIGHT.';root.appendChild(note);}
    if(payload.secondary)root.appendChild(equation(String(payload.secondary),true,String(payload.secondaryFallback||'')));
    return {ready:true};
  };
  window.visionMathPan = (delta) => {document.querySelectorAll('.equation').forEach(node=>node.scrollBy({left:Number(delta)||0,behavior:'auto'}));return true;};
  window.visionMathScroll = (delta) => {window.scrollBy(0,Number(delta)||0);return true;};
})();
