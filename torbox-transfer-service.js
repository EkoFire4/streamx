import {recoverTorBoxTransfer} from './torbox-transfer-status.js';
import {durableTransferClaim} from './transfer-reservations.js';
import {submitTorBoxCachedTransfer} from './torbox-retrieval.js';
// Internal only; caller must independently establish source authorisation and
// explicit transfer consent. No public route or automatic stream GET mutation.
export async function retrieveTorBoxSource(env,input,fetcher=fetch){
 if(env.ENABLE_TORBOX_RETRIEVAL!=='true'||!env.TRANSFER_RESERVATIONS)return {state:'blocked'};
 if(!input?.authorised||!input?.consent||!Number.isSafeInteger(input.expected?.index)||input.expected.index<0||typeof input.expected.path!=='string')return {state:'blocked'};
 const prior=await recoverTorBoxTransfer(input.token,input.hash,input.expected,fetcher);
 if(prior.state!=='unknown')return prior;
 const result=await submitTorBoxCachedTransfer(input,{claim:durableTransferClaim(env.TRANSFER_RESERVATIONS),fetcher});
 if(['submitted','reserved','existing','unknown'].includes(result.state)){
 const recovered=await recoverTorBoxTransfer(input.token,input.hash,input.expected,fetcher);
 if(recovered.state!=='unknown')return recovered;
 }
 return result;
}
