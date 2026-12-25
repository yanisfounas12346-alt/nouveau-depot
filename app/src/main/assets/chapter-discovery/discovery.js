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
if(typeof module!=="undefined"&&module.exports)module.exports={classify};
if(typeof document!=="undefined"&&window.top===window){
 let timer=null,sending=false,again=false;
 const schedule=()=>{if(timer!==null)return;timer=setTimeout(()=>{timer=null;void report();},500);};
 async function report(){
   if(sending){again=true;return;}
   const rows=[],images=[];
   for(const img of document.images){
     if(rows.length>=5000)break;
     images.push(img);
     const rect=img.getBoundingClientRect();
     const style=getComputedStyle(img);
     rows.push({width:img.naturalWidth||Number(img.getAttribute("width"))||rect.width,
       height:img.naturalHeight||Number(img.getAttribute("height"))||rect.height,
       loaded:img.complete&&img.naturalWidth>0,
       visible:img.getClientRects().length>0&&style.visibility!=="hidden"&&style.display!=="none"});
   }
   const data=classify(rows);
   const payload={type:"chapter-candidates-v1",url:location.href,pages:data.pages,truncated:data.truncated||document.images.length>5000};
   const selected=images.filter((img,i)=>classify([rows[i]]).pages.length===1).slice(0,300);
   const sources=selected.map(img=>img.currentSrc);
   sending=true;
   try{
     const ack=await browser.runtime.sendNativeMessage("mangavoice",payload);
     if(ack&&typeof ack.capture==="string"){
       const token=ack.capture,url=payload.url;
       try{
         if(ack.count!==selected.length||data.truncated||payload.truncated||selected.length===0)throw Error("count");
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
         await browser.runtime.sendNativeMessage("mangavoice",{type:"capture-end-v1",url,token,title:document.title.slice(0,160)});
       }catch(e){try{await browser.runtime.sendNativeMessage("mangavoice",{type:"capture-error-v1",url,token});}catch(ignored){}}
     }
     else if(ack!==true)setTimeout(schedule,1500);
   }
   catch(e){setTimeout(schedule,1500);}
   finally{sending=false;if(again){again=false;schedule();}}
 }
 const observer=new MutationObserver(schedule);
 observer.observe(document.documentElement,{subtree:true,childList:true,attributes:true,attributeFilter:["src","srcset","width","height","class","style","hidden"]});
 document.addEventListener("load",schedule,true);
 window.addEventListener("pageshow",schedule);
 window.addEventListener("resize",schedule);
 window.addEventListener("popstate",schedule);
 window.addEventListener("hashchange",schedule);
 // Periodic scan covers SPA URL changes and layout changes without forcing downloads.
 setInterval(schedule,3000);
 schedule();
}
