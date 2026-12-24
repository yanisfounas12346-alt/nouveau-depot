const assert=require("node:assert/strict");
const {classify}=require("../app/src/main/assets/chapter-discovery/discovery.js");
const row=(width,height,loaded=true,visible=true)=>({width,height,loaded,visible});
assert.deepEqual(classify([row(50,50),row(800,1200),row(700,1000,false),row(800,1000,true,false),row(1000,100)]),{pages:[{order:1,width:800,height:1200,loaded:true},{order:2,width:700,height:1000,loaded:false}],truncated:false});
assert.equal(classify([]).pages.length,0);
assert.equal(classify(Array(301).fill(row(800,1200))).pages.length,300);
assert.equal(classify(Array(301).fill(row(800,1200))).truncated,true);
assert.equal(classify([row(NaN,1000),row(999999,1000)]).pages.length,0);
console.log("Chapter candidate classifier: 5 checks passed");
