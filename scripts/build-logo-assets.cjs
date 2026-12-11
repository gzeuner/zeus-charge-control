const fs = require("node:fs");
const path = require("node:path");

// Draw the app branding as vector shapes. The original README image is separate.
const destination = path.resolve(
  __dirname,
  "../src/main/resources/static/images",
);
const monitor = `<rect x="8" y="7" width="84" height="65" rx="13" fill="#102d38" stroke="#21c7d5" stroke-width="4"/>
  <rect x="14" y="13" width="72" height="53" rx="8" fill="none" stroke="#a4f5ef" stroke-width="1.5"/>
  <path d="M22 24h25v7h-8v23h-9V31h-8zm31 0h25v7h-8v23h-9V31h-8z" fill="#80eee7"/>
  <path d="M43 72h14l2 8h9v5H32v-5h9z" fill="#102d38" stroke="#21c7d5" stroke-width="3" stroke-linejoin="round"/>`;
const wordmark = `<text x="4" y="67" font-family="Arial, sans-serif" font-weight="800" font-size="68" letter-spacing="1" fill="#087d82" stroke="#b4faf2" stroke-width="1.5" paint-order="stroke">ZEUS</text>
  <path d="M211 14l-11 24h9l-5 20 19-28h-10l7-16z" fill="#f2bf57" stroke="#102d38" stroke-width="1.5" stroke-linejoin="round"/>
  <text x="6" y="91" font-family="Arial, sans-serif" font-weight="700" font-size="16" letter-spacing="2.3" fill="#087d82" stroke="#b4faf2" stroke-width="0.7" paint-order="stroke">CHARGE CONTROL</text>`;
const assets = [
  ["zeus-monitor.svg", "0 0 100 92", monitor],
  ["zeus-wordmark.svg", "0 0 240 100", wordmark],
  [
    "zeus-logo.svg",
    "0 0 240 225",
    `<g transform="translate(70 0)">${monitor}</g>\n  <g transform="translate(0 118)">${wordmark}</g>`,
  ],
];
for (const [name, viewBox, artwork] of assets) {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${viewBox}" role="img">\n  ${artwork}\n</svg>\n`;
  fs.writeFileSync(path.join(destination, name), svg);
  console.log(`Created ${name}`);
}
