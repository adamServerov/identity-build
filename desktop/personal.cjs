const config = require('./package.json').build
module.exports = {
  ...config,
  electronLanguages:['en-US','ru'],
  ...(process.env.ELECTRON_DIST ? {electronDist:process.env.ELECTRON_DIST}:{}),
  win:{...config.win,signAndEditExecutable:false},
  portable:{artifactName:'Sobran-Personal-PC.exe'}
}
