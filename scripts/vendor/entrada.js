// Ponto de entrada do pacote de terceiros da loja. Para atualizar versões:
//   cd scripts/vendor && npm install --ignore-scripts && npm run build
// e faça commit do react-bundle.js gerado. Exporte aqui tudo que main.js/experience.js importam.
import React, { useEffect, useMemo, useRef, useState } from "react";
import { createRoot } from "react-dom/client";
import htm from "htm";

export default React;
export { useEffect, useMemo, useRef, useState, createRoot, htm };
