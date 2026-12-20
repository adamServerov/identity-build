const assert = require('node:assert/strict');
const { _electron } = require('playwright');
(async()=>{
 const app=await _electron.launch({executablePath:process.env.EXE,timeout:45000});
 try{
  const w=await app.firstWindow();
  await w.waitForLoadState('domcontentloaded');
  assert.equal(await w.evaluate(async()=> (await window.desk.getSettings()).closeToTray),false);
  assert.equal(await w.evaluate(()=>typeof wakeGraph),'function');
  const closed=app.waitForEvent('close',{timeout:10000});
  await app.evaluate(({BrowserWindow})=>{setTimeout(()=>BrowserWindow.getAllWindows()[0].close(),150)});
  await closed;
  console.log('Installed window closed and process exited');
 }finally{await app.close().catch(()=>{});}
})().catch(err=>{console.error(err);process.exit(1)});
