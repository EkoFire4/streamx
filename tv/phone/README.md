Rebuild the offline AES-GCM helper from tv/phone with
`npm install --no-save @noble/ciphers@1.3.0 esbuild@0.25.12` and
`npx esbuild send.js --bundle --minify --outfile=../src/main/assets/send.js`.
Keep the noble license in assets. The temporary local HTTP page cannot authenticate itself
against an active network attacker. Only use trusted home networks. The QR fragment
holds the random AES key, never the manifest. The phone encrypts the paste before POST.
