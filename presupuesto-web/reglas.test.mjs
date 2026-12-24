// Prueba las reglas de seguridad contra el emulador de Firestore:
//   npx firebase-tools emulators:exec --only firestore --project demo-presupuesto "node --test reglas.test.mjs"
import test, { before, after } from 'node:test';
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { doc, getDoc, setDoc, getDocs, collection, deleteDoc } from 'firebase/firestore';

const DUENO = 'dueno@gmail.com';
let env;
before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-presupuesto',
    firestore: { rules: readFileSync('firestore.rules', 'utf8').replaceAll('TU_CORREO@gmail.com', DUENO) },
  });
  await env.withSecurityRulesDisabled(async (c) => {
    await setDoc(doc(c.firestore(), 'permitidos', 'amigo@gmail.com'), { desde: 1 });
    await setDoc(doc(c.firestore(), 'usuarios', 'uid-amigo'), { json: '{}' });
  });
});
after(async () => env?.cleanup());

const como = (uid, email, verificado = true) => env.authenticatedContext(uid, { email, email_verified: verificado }).firestore();

test('el propietario ve y gestiona la lista de permitidos', async () => {
  const db = como('uid-dueno', DUENO);
  await assertSucceeds(getDocs(collection(db, 'permitidos')));
  await assertSucceeds(setDoc(doc(db, 'permitidos', 'nuevo@gmail.com'), { desde: 1 }));
  await assertSucceeds(deleteDoc(doc(db, 'permitidos', 'nuevo@gmail.com')));
  await assertSucceeds(setDoc(doc(db, 'usuarios', 'uid-dueno'), { json: '{}' }));
});

test('un amigo autorizado usa sus datos pero no toca la lista', async () => {
  const db = como('uid-amigo', 'amigo@gmail.com');
  await assertSucceeds(getDoc(doc(db, 'permitidos', 'amigo@gmail.com')));
  await assertSucceeds(setDoc(doc(db, 'usuarios', 'uid-amigo'), { json: '{"a":1}' }));
  await assertFails(getDocs(collection(db, 'permitidos')));
  await assertFails(setDoc(doc(db, 'permitidos', 'otro@gmail.com'), { desde: 1 }));
  await assertFails(getDoc(doc(db, 'usuarios', 'uid-dueno')));       // datos de otro
});

test('alguien no autorizado no puede leer ni escribir nada', async () => {
  const db = como('uid-intruso', 'intruso@gmail.com');
  await assertSucceeds(getDoc(doc(db, 'permitidos', 'intruso@gmail.com'))); // puede ver que NO está
  await assertFails(getDoc(doc(db, 'permitidos', 'amigo@gmail.com')));
  await assertFails(setDoc(doc(db, 'usuarios', 'uid-intruso'), { json: '{}' }));
  await assertFails(getDoc(doc(db, 'usuarios', 'uid-amigo')));
  await assertFails(setDoc(doc(db, 'permitidos', 'intruso@gmail.com'), { desde: 1 })); // no se autoriza a sí mismo
});

test('sin sesión o con correo sin verificar no hay acceso', async () => {
  const anon = env.unauthenticatedContext().firestore();
  await assertFails(getDoc(doc(anon, 'usuarios', 'uid-amigo')));
  await assertFails(getDocs(collection(anon, 'permitidos')));
  const sinVerificar = como('uid-falso', DUENO, false);
  await assertFails(getDocs(collection(sinVerificar, 'permitidos')));
});

test('un correo en mayúsculas se trata igual', async () => {
  const db = como('uid-amigo', 'Amigo@Gmail.com');
  await assertSucceeds(setDoc(doc(db, 'usuarios', 'uid-amigo'), { json: '{}' }));
});
