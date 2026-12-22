// Ponto de entrada do pacote de terceiros da loja. Para atualizar versões:
//   cd scripts/vendor && npm install --ignore-scripts && npm run build
// e faça commit do react-bundle.js gerado. Exporte aqui tudo que main.js/experience.js importam.
// Usa Preact pela camada compatível com React: mesma forma de escrever, cerca de 10x menor
// e bem mais leve para abrir em celular fraco. O nome do arquivo continua react-bundle.js.
import React, { useEffect, useMemo, useRef, useState } from "preact/compat";
import { createRoot } from "preact/compat/client";
import htm from "htm";

export default React;
export { useEffect, useMemo, useRef, useState, createRoot, htm };
