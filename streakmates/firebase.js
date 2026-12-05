import { initializeApp } from "firebase/app";
import { getFirestore } from "firebase/firestore";
import { getAI, getGenerativeModel, GoogleAIBackend } from "firebase/ai";

const firebaseConfig = {
  apiKey: "AIzaSyAH_yHxSebYHCpDGODIl2fmdbACo1czids",
  authDomain: "tracker-37e6e.firebaseapp.com",
  projectId: "tracker-37e6e",
  appId: "1:1004636414490:web:951c035da59a6f7ca2e7a3"
};

const app = initializeApp(firebaseConfig);
export const db = getFirestore(app);

// Use the no-cost Gemini Developer API backend
export const ai = getAI(app, { backend: new GoogleAIBackend() });
export const model = getGenerativeModel(ai, { model: "gemini-3.7-flash" });
