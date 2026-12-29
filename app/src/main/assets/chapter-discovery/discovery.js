"use strict";
function classify(rows){
 const pages=[];let truncated=false;
 for(const r of rows){
   const w=Math.round(r.width),h=Math.round(r.height);
   if(!r.visible||!Number.isFinite(w)||!Number.isFinite(h)||w<350||h<450||w>60000||h>60000||h/w<0.6||h/w>20)continue;
   if(pages.length===300){truncated=true;break;}
   pages.push({order:pages.length+1,width:w,height:h,loaded:!!r.loaded});
 }
 return {pages,truncated};
}
function readiness(pages,truncated,unresolved,duplicates,stable,expected=0){
  if(truncated)return "limit";
  if(unresolved>0)return "unresolved";
  if(duplicates>0)return "duplicates";
  if(!pages.length)return "empty";
  if(pages.some(p=>!p.loaded))return "pending";
  if(expected>0&&expected!==pages.length)return "count";
  if(stable<2)return "unstable";
  return "ready";
}
if(typeof module!=="undefined"&&module.exports)module.exports={classify,readiness};
if(typeof document!=="undefined"&&window.top===window){
 let timer=null,sending=false,again=false,stable=0,previous="",revision=0,lastStableAt=0;
 let scrollId=0,scrollTimer=null,scrolling=false;
 let nextImageId=0;const imageIds=new WeakMap(),imageSources=new WeakMap();
 const schedule=()=>{if(timer!==null)return;timer=setTimeout(()=>{timer=null;void report();},500);};
 function snapshot(){
   const rows=[],images=[];let unresolved=0;
   for(const img of document.images){
     if(rows.length>=5000)break;
     images.push(img);
     const rect=img.getBoundingClientRect();
     const style=getComputedStyle(img);
     if(!imageIds.has(img)||imageSources.get(img)!==img.currentSrc){
       imageIds.set(img,++nextImageId);imageSources.set(img,img.currentSrc);
     }
     rows.push({width:img.naturalWidth||Number(img.getAttribute("width"))||rect.width,
       height:img.naturalHeight||Number(img.getAttribute("height"))||rect.height,
       loaded:img.complete&&img.naturalWidth>0,
       visible:img.getClientRects().length>0&&style.visibility!=="hidden"&&style.display!=="none"});
   }
   const data=classify(rows);
   const selected=images.filter((img,i)=>classify([rows[i]]).pages.length===1).slice(0,300);
   const sources=selected.map(img=>img.currentSrc);
   for(let i=0;i<images.length;i++){
     const img=images[i],r=rows[i];
     if(r.visible&&!r.loaded&&!classify([r]).pages.length
        &&(r.width>=350||r.height>=450||img.loading==="lazy"||img.hasAttribute("data-src")||img.hasAttribute("data-original")))unresolved++;
   }
   const nonempty=sources.filter(Boolean),duplicates=nonempty.length-new Set(nonempty).size;
   const truncated=data.truncated||document.images.length>5000;
   const fingerprint=JSON.stringify([location.href,selected.map((img,i)=>[imageIds.get(img),sources[i],data.pages[i].width,data.pages[i].height,data.pages[i].loaded]),truncated,unresolved,duplicates]);
   return {selected,sources,data,unresolved,duplicates,truncated,fingerprint};
 }
 // Manual captures only sample a decoded <img>. Never re-fetch it or read a surface screenshot.
 function visibleBox(img) {
   if(!img.complete||!img.naturalWidth||!img.naturalHeight||!img.isConnected)return null;
   const s=getComputedStyle(img),r=img.getBoundingClientRect(),v=window.visualViewport;
   if(s.visibility!=="visible"||s.display==="none"||+s.opacity===0||r.width<1||r.height<1)return null;
   if(s.transform!=="none"||s.clipPath!=="none"||parseFloat(s.paddingLeft)||parseFloat(s.paddingRight)||
      parseFloat(s.paddingTop)||parseFloat(s.paddingBottom)||parseFloat(s.borderLeftWidth)||
      parseFloat(s.borderRightWidth)||parseFloat(s.borderTopWidth)||parseFloat(s.borderBottomWidth))return null;
   if(s.objectFit!=="fill"&&Math.abs(r.width/r.height*img.naturalHeight/img.naturalWidth-1)>.02)return null;
   const vx=v?v.offsetLeft:0,vy=v?v.offsetTop:0;
   const x=Math.max(vx,r.left),y=Math.max(vy,r.top);
   const w=Math.min(vx+(v?v.width:innerWidth),r.right)-x,h=Math.min(vy+(v?v.height:innerHeight),r.bottom)-y;
   if(w<80||h<64)return null;
   for(const a of [.2,.5,.8])for(const b of [.2,.5,.8]){
     if(document.elementFromPoint(x+w*a,y+h*b)!==img)return null;
   }
   const sx=Math.max(0,Math.round((x-r.left)*img.naturalWidth/r.width));
   const sy=Math.max(0,Math.round((y-r.top)*img.naturalHeight/r.height));
   return {sx,sy,sw:Math.min(img.naturalWidth-sx,Math.round(w*img.naturalWidth/r.width)),
     sh:Math.min(img.naturalHeight-sy,Math.round(h*img.naturalHeight/r.height)),area:Math.round(w*h)};
 }
 async function zone(ack,payload,selected) {
   const url=payload.url,token=ack.zone;
   const send=(type,fields)=>browser.runtime.sendNativeMessage("mangavoice",{type,url,token,...fields});
   let canvas;
   try{
     if(location.href!==url||scrolling||ack.scrollId!==scrollId)throw Error("changed");
     let img=null,box=null;
     if(ack.order>0){
       if(ack.revision!==payload.revision||snapshot().fingerprint!==previous)throw Error("changed");
       img=selected[ack.order-1];
       if(!img||!img.complete||!img.naturalWidth||!img.naturalHeight)throw Error("missing");
       box={sx:0,sy:0,sw:img.naturalWidth,sh:img.naturalHeight};
     }else{
       // A long strip or small image may not meet the automatic chapter classifier.
       for(let i=0;i<Math.min(document.images.length,5000);i++){
         const el=document.images[i],b=visibleBox(el);
         if(b&&(!box||b.area>box.area)){img=el;box=b;}
       }
     }
     if(!img||!box||box.sw<32||box.sh<32||!imageIds.has(img))throw Error("missing");
     const src=img.currentSrc,iw=img.naturalWidth,ih=img.naturalHeight;
     const {sx,sy,sw,sh}=box;
     if(!src||!img.isConnected||!img.complete)throw Error("missing");
     if(imageSources.get(img)!==src)throw Error("changed");
     // Do not silently shrink a whole very long page to an illegible thumbnail.
     const scale=Math.min(1,2600/Math.max(sw,sh),Math.sqrt(2350000/(sw*sh)));
     if(scale<0.6)throw Error("long");
     const width=Math.max(1,Math.floor(sw*scale)),height=Math.max(1,Math.floor(sh*scale));
     function unchanged(){
       return img.isConnected&&img.currentSrc===src&&img.naturalWidth===iw&&img.naturalHeight===ih&&
         location.href===url&&scrollId===ack.scrollId&&!scrolling&&
         (ack.order>0?snapshot().fingerprint===previous:JSON.stringify(visibleBox(img))===JSON.stringify(box));
     }
     if(await send("zone-start-v1",{image:imageIds.get(img),order:selected.indexOf(img)+1,
       sx,sy,sw,sh,iw,ih,width,height})!==true)return;
     if(!unchanged())throw Error("changed");
     canvas=document.createElement("canvas");canvas.width=width;canvas.height=height;
     const ctx=canvas.getContext("2d",{alpha:false});
     ctx.fillStyle="#fff";ctx.fillRect(0,0,width,height);
     ctx.drawImage(img,sx,sy,sw,sh,0,0,width,height);
     const blob=await new Promise(resolve=>canvas.toBlob(resolve,"image/jpeg",.94));
     canvas.width=0;canvas.height=0;
     if(!blob||blob.type!=="image/jpeg"||blob.size<1||blob.size>4194304)throw Error("size");
     // Encode only one 72 KiB slice at a time. Every non-final slice is divisible by three.
     const step=73728;
     let number=0;
     for(let offset=0;offset<blob.size;offset+=step){
       if(!unchanged())throw Error("changed");
       const data=await new Promise((resolve,reject)=>{
         const reader=new FileReader();
         reader.onload=()=>resolve(reader.result.slice(reader.result.indexOf(",")+1));
         reader.onerror=()=>reject(Error("read"));
         reader.readAsDataURL(blob.slice(offset,offset+step));
       });
       if(await send("zone-chunk-v1",{number:number++,data})!==true)return;
     }
     if(!unchanged())throw Error("changed");
     await send("zone-end-v1",{chunks:number,title:document.title.slice(0,160)});
   }catch(e){
     try{await send("zone-error-v1",{reason:e.name==="SecurityError"?"cors":e.message});}catch(ignored){}
   }finally{if(canvas){canvas.width=0;canvas.height=0;}}
 }
 async function report(){
   if(sending){again=true;return;}
   const {selected,sources,data,unresolved,duplicates,truncated,fingerprint}=snapshot();
   const now=Date.now();
   if(fingerprint!==previous){previous=fingerprint;revision++;stable=1;lastStableAt=now;}
   else if(now-lastStableAt>=1000){stable=Math.min(3,stable+1);lastStableAt=now;}
   const payload={type:"chapter-candidates-v1",url:location.href,pages:data.pages,truncated,unresolved,duplicates,stable,revision,scrollId,scrolling,
     readiness:readiness(data.pages,truncated,unresolved,duplicates,stable)};
   sending=true;
   try{
     const ack=await browser.runtime.sendNativeMessage("mangavoice",payload);
     if(ack&&typeof ack.zone==="string")await zone(ack,payload,selected);
     else if(ack&&typeof ack.capture==="string"){
       const token=ack.capture,url=payload.url;
       try{
         if(ack.count!==selected.length||ack.revision!==revision||payload.readiness!=="ready")throw Error("count");
         for(let i=0;i<selected.length;i++){
           const img=selected[i];
           if(location.href!==url||!img.isConnected||img.currentSrc!==sources[i]||!img.complete||!img.naturalWidth)throw Error("changed");
           // Canvas uses the existing decoded image. Browser same-origin/CORS restrictions apply.
           const scale=Math.min(1,2600/Math.max(img.naturalWidth,img.naturalHeight));
           const canvas=document.createElement("canvas");
           canvas.width=Math.max(1,Math.round(img.naturalWidth*scale));
           canvas.height=Math.max(1,Math.round(img.naturalHeight*scale));
           const ctx=canvas.getContext("2d",{alpha:false});ctx.fillStyle="#fff";ctx.fillRect(0,0,canvas.width,canvas.height);
           ctx.drawImage(img,0,0,canvas.width,canvas.height);
           const encoded=canvas.toDataURL("image/jpeg",0.92);
           canvas.width=0;canvas.height=0;
           if(!encoded.startsWith("data:image/jpeg;base64,")||encoded.length>5592431)throw Error("size");
           const ok=await browser.runtime.sendNativeMessage("mangavoice",{type:"capture-page-v1",url,token,index:i+1,jpeg:encoded.slice(23)});
           if(ok!==true)throw Error("rejected");
         }
         // Repeat the full scan, including pending pages, sizes, order and URL.
         if(snapshot().fingerprint!==fingerprint)throw Error("changed");
         await browser.runtime.sendNativeMessage("mangavoice",{type:"capture-end-v1",url,token,title:document.title.slice(0,160)});
       }catch(e){try{await browser.runtime.sendNativeMessage("mangavoice",{type:"capture-error-v1",url,token});}catch(ignored){}}
     }
     else if(ack!==true)setTimeout(schedule,1500);
   }
   catch(e){setTimeout(schedule,1500);}
   finally{sending=false;if(again){again=false;schedule();}}
 }
 const observer=new MutationObserver(schedule);
 observer.observe(document.documentElement,{subtree:true,childList:true,attributes:true,attributeFilter:["src","srcset","width","height","class","style","hidden","loading","data-src","data-original"]});
 const scrolled=()=>{
   scrolling=true;clearTimeout(scrollTimer);
   scrollTimer=setTimeout(()=>{scrolling=false;scrollId++;schedule();},650);
 };
 document.addEventListener("scroll",scrolled,true);
 if(window.visualViewport)window.visualViewport.addEventListener("scroll",scrolled);
 document.addEventListener("load",schedule,true);
 window.addEventListener("pageshow",schedule);
 window.addEventListener("resize",schedule);
 window.addEventListener("popstate",schedule);
 window.addEventListener("hashchange",schedule);
 // Periodic scan covers SPA URL changes and layout changes without forcing downloads.
 setInterval(schedule,3000);
 schedule();
}
