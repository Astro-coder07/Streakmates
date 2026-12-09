import { db, model } from "./firebase";
import { collection, addDoc } from "firebase/firestore";

export async function splitGoalAndSave(goal, dailyMinutes) {
  const prompt = `Break down this goal: "${goal}" into a daily schedule. The user has ${dailyMinutes} mins/day. Return a JSON array: [{"day": 1, "task": "task details"}]`;
  
  const result = await model.generateContent({
    contents: [{ role: 'user', parts: [{ text: prompt }] }],
    generationConfig: { responseMimeType: "application/json" } // Ensures JSON format
  });
  
  const dailyTasks = JSON.parse(result.response.text());

  // Save daily schedule tasks directly into Firestore
  for (const task of dailyTasks) {
    await addDoc(collection(db, "users", "USER_ID", "schedules"), task);
  }
}
export async function askAssistant(question, currentSchedule) {
  const prompt = `Context: The user's current schedule is ${JSON.stringify(currentSchedule)}. Question: ${question}`;
  const result = await model.generateContent(prompt);
  return result.response.text();
}
