// Apply to the existing Vercel source, retaining HoneyForge's own profile encoder.
import {installTV,installPanel} from '../tv-install.js';
export function integrate(html){
  const marker='<div class="link" id="lnk">';
  if(html.includes('id="mf-tv"')||!html.includes(marker)||!html.includes('</body>'))throw Error('Unexpected HoneyForge version');
  const [button,dialog]=installPanel.split('<dialog');
  const action=button.replace('id="mf-tv"', 'id="mf-tv" data-ready="${p.rows.length||p.ai.length||p.cols.some(c=>c.r.length)?\'yes\':\'no\'}"');
  const modal='<dialog data-mode="catalogue"'+dialog.replace('Connect MediaForge','Import HoneyForge or another catalogue')
    .replace('Install in MediaForge TV','Install HoneyForge in MediaForge TV')
    .replace('Use the QR code on your own TV only.','Verify and save will replace the active TV catalogue. Only pair with your own TV.');
  return html.replace(marker,action+marker).replace('</body>',modal+
    '<style>main>section,main>aside{min-width:0}#view .row{flex-wrap:wrap}#qr img,#qr canvas{max-width:100%;height:auto!important}@media(max-width:640px){header{flex-wrap:wrap;padding:12px}.profiles{margin:0}main{padding:12px}.steps{display:grid;grid-template-columns:1fr 1fr}.card{overflow-wrap:anywhere}.row>*{max-width:100%}}#mf-dialog [hidden]{display:none!important}#mf-dialog::backdrop{background:#050910cf}#mf-dialog button{margin:8px 6px 0 0}#mf-dialog input{width:100%}#mf-result{font-size:14px;line-height:1.5}</style><script>'+installTV+'</script></body>');
}
