const assert = require('node:assert/strict');
const { _electron } = require('playwright');
(async()=>{
 const app=await _electron.launch({executablePath:process.env.EXE,timeout:45000});
 try{
  const w=await app.firstWindow();
  await w.waitForLoadState('domcontentloaded');
  assert.equal(await w.evaluate(async()=> (await window.desk.getSettings()).closeToTray),false);
  assert.equal(await w.evaluate(()=>typeof wakeGraph),'function');
  const errors=[];
  w.on('pageerror',e=>errors.push(e.message));
  await w.evaluate(()=>journey());
  await w.waitForFunction(()=>G.nodes.length>0 && G.raf===0 && G.alpha<=.005,null,{timeout:25000});
  console.log('Settled graph',await w.evaluate(()=>[G.nodes.length,G.edges.length]));
  await w.locator('#gq').fill('wake');
  await w.locator('#gc').hover();
  await w.mouse.wheel(0,-50);
  assert.deepEqual(errors,[]);
  const closed=app.waitForEvent('close',{timeout:10000});
  await app.evaluate(({BrowserWindow})=>{setTimeout(()=>BrowserWindow.getAllWindows()[0].close(),150)});
  await closed;
  console.log('Installed window closed and process exited');
 }finally{await app.close().catch(()=>{});}
})().catch(err=>{console.error(err);process.exit(1)});
