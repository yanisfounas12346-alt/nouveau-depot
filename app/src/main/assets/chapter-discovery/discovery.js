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
 let timer=null,last="",sending=false,again=false;
 const schedule=()=>{if(timer!==null)return;timer=setTimeout(()=>{timer=null;void report();},500);};
 async function report(){
   if(sending){again=true;return;}
   const rows=[];
   for(const img of document.images){
     if(rows.length>=5000)break;
     const rect=img.getBoundingClientRect();
     const style=getComputedStyle(img);
     rows.push({width:img.naturalWidth||Number(img.getAttribute("width"))||rect.width,
       height:img.naturalHeight||Number(img.getAttribute("height"))||rect.height,
       loaded:img.complete&&img.naturalWidth>0,
       visible:img.getClientRects().length>0&&style.visibility!=="hidden"&&style.display!=="none"});
   }
   const data=classify(rows);
   const payload={type:"chapter-candidates-v1",url:location.href,pages:data.pages,truncated:data.truncated||document.images.length>5000};
   const serialized=JSON.stringify(payload);
   if(last===serialized)return;
   sending=true;
   try{const ack=await browser.runtime.sendNativeMessage("mangavoice",payload);if(ack===true)last=serialized;else setTimeout(schedule,1500);}
   catch(e){setTimeout(schedule,1500);}
   finally{sending=false;if(again){again=false;schedule();}}
 }
 const observer=new MutationObserver(schedule);
 observer.observe(document.documentElement,{subtree:true,childList:true,attributes:true,attributeFilter:["src","srcset","width","height","class","style","hidden"]});
 document.addEventListener("load",schedule,true);
 window.addEventListener("pageshow",()=>{last="";schedule();});
 window.addEventListener("resize",schedule);
 window.addEventListener("popstate",schedule);
 window.addEventListener("hashchange",schedule);
 // Periodic scan covers SPA URL changes and layout changes without forcing downloads.
 setInterval(schedule,3000);
 schedule();
}
