import {durableTransferClaim} from './transfer-reservations.js';
import {submitTorBoxCachedTransfer} from './torbox-retrieval.js';
// Internal only; caller must independently establish source authorisation and
// explicit transfer consent. No public route or automatic stream GET mutation.
export async function retrieveTorBoxSource(env,input,fetcher=fetch){
 if(env.ENABLE_TORBOX_RETRIEVAL!=='true'||!env.TRANSFER_RESERVATIONS)return {state:'blocked'};
 return submitTorBoxCachedTransfer(input,{claim:durableTransferClaim(env.TRANSFER_RESERVATIONS),fetcher});
}
