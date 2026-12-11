const fs = require("node:fs");
const path = require("node:path");

// Reuse the original pixels: no redrawn lettering or generated logo variants.
// SVG viewBoxes crop the artwork; the alpha mask removes the dark outer matte
// while retaining cyan edges and the original dark monitor screen.
const root = path.resolve(__dirname, "..");
const source = fs
  .readFileSync(path.join(root, "images/zeus-charge-control-640x480.png"))
  .toString("base64");
const destination = path.join(root, "src/main/resources/static/images");
const assets = [
  ["zeus-wordmark.svg", "180 278 290 106", 290, 106, false],
  ["zeus-monitor.svg", "222 101 194 171", 194, 171, true],
  ["zeus-logo.svg", "170 98 300 300", 300, 300, true],
];

for (const [name, viewBox, width, height, monitor] of assets) {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}" viewBox="${viewBox}">
  <defs>
    <image id="original" width="640" height="480" href="data:image/png;base64,${source}"/>
    <filter id="cyan-alpha" x="0" y="0" width="640" height="480" filterUnits="userSpaceOnUse" color-interpolation-filters="sRGB">
      <feColorMatrix type="matrix" values="0 0 0 0 1  0 0 0 0 1  0 0 0 0 1  -12 12 0 0 -2"/>
      <feMorphology operator="dilate" radius="1.4"/>
      <feGaussianBlur stdDeviation="0.3"/>
    </filter>
    <mask id="cutout" x="0" y="0" width="640" height="480" maskUnits="userSpaceOnUse" style="mask-type:alpha">
      <use href="#original" filter="url(#cyan-alpha)"/>
${monitor ? '      <rect x="242" y="122" width="154" height="110" rx="13" fill="white"/>\n' : ""}    </mask>
  </defs>
  <use href="#original" mask="url(#cutout)"/>
</svg>
`;
  fs.writeFileSync(path.join(destination, name), svg);
  console.log(`Created ${name} (${width} x ${height})`);
}
