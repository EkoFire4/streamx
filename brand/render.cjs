// Run from the repository root with Playwright and Chromium installed.
const fs=require('fs'),{chromium}=require('playwright');
const svg=fs.readFileSync('brand/mark.svg','utf8').trim();
const out='tv/src/main/res/drawable/';
(async()=>{
 const browser=await chromium.launch({executablePath:process.env.CHROMIUM||'/usr/bin/chromium'});
 try{
 const page=await browser.newPage();
 for(const [name,width,height,size] of [['mark',320,240,320],['icon',192,192,132],['banner',320,180,61],['splash',1280,720,244]]){
  const wide=width>height&&name!=='mark';
  await page.setViewportSize({width,height});
  await page.setContent(`<style>
   body{margin:0;display:flex;align-items:center;justify-content:center;overflow:hidden;height:100vh;
   background:${name==='mark'?'transparent':'radial-gradient(ellipse at 70% 110%,#232632,#070a11 80%)'};
   font:bold 10vw Arial,sans-serif;color:white;letter-spacing:-.55vw;gap:2.5vw}
   svg{width:${size}px;height:auto}
   i{position:absolute;top:82%;left:14%;width:170%;height:60%;border-radius:50%;transform:rotate(-8deg);
   background:#05070d;box-shadow:0 -.25vw .25vw #ffe29d,0 -.45vw 1vw #ff9417,0 -2vw 9vw #bb5400}
   small{position:absolute;top:70%;font:2vw Arial,sans-serif;letter-spacing:.27vw;color:#ffd589}
  </style>${svg}${wide?'Ekovia<i></i>':''}${name==='splash'?'<small>Your entertainment. One home.</small>':''}`);
  await page.screenshot({path:out+name+'.png',omitBackground:true});
 }
 }finally{await browser.close()}
})();
