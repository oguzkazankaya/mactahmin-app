// logo.svg -> PWA / iOS simgeleri (docs/assets/apple-touch-icon.png, icon-192/512, icon-maskable-512). Depo kökünden: node tools/logo/icons.js
const {chromium}=require('playwright');const fs=require('fs');
(async()=>{const b=await chromium.launch();const svg=fs.readFileSync('docs/assets/logo.svg','utf8');
const mk=async(name,size,bg,scale)=>{const p=await b.newPage({viewport:{width:size,height:size}});
await p.setContent(`<body style="margin:0;width:${size}px;height:${size}px;display:flex;align-items:center;justify-content:center;background:${bg}">${svg.replace('<svg',`<svg width="${size*scale}" height="${size*scale}"`)}</body>`);
await p.screenshot({path:'docs/assets/'+name,omitBackground:bg==='transparent'});await p.close();};
const G='linear-gradient(#13804A,#0B4D2C)';
await mk('apple-touch-icon.png',180,'#0E5A31',1.12);await mk('icon-192.png',192,'transparent',1);await mk('icon-512.png',512,'transparent',1);await mk('icon-maskable-512.png',512,'#0E5A31',0.8);
await b.close()})();
