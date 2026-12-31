import { useEffect, useState } from "react";
import { deleteEnergyLog, getEnergyLogs, saveEnergyLog } from "../services/energyLogService";
import {
  addSymptomLog,
  deleteSymptomLog,
  getSymptomLogs,
  getSymptomOptions,
} from "../services/symptomLogService";

// Loads the energy and symptom logs once for a page, and saves changes to
// them. The DailyLog component shows one date of the result.
export function useDailyLogs() {
  const [options, setOptions] = useState([]);
  const [energyLogs, setEnergyLogs] = useState([]);
  const [symptomLogs, setSymptomLogs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);

  // Increases with every saved change, so a page can reload what depends on the logs
  const [changeCount, setChangeCount] = useState(0);
  const recordChange = () => setChangeCount((count) => count + 1);

  useEffect(() => {
    async function loadLogs() {
      try {
        const [loadedOptions, loadedEnergy, loadedSymptoms] = await Promise.all([
          getSymptomOptions(),
          getEnergyLogs(),
          getSymptomLogs(),
        ]);

        setOptions(loadedOptions);
        setEnergyLogs(loadedEnergy);
        setSymptomLogs(loadedSymptoms);
      } catch (error) {
        setLoadError(error.message);
      } finally {
        setLoading(false);
      }
    }

    loadLogs();
  }, []);

  async function saveEnergy(date, rating) {
    const saved = await saveEnergyLog(date, rating);
    setEnergyLogs((current) => [...current.filter((log) => log.logDate !== date), saved]);
    recordChange();
  }

  async function removeEnergy(date) {
    await deleteEnergyLog(date);
    setEnergyLogs((current) => current.filter((log) => log.logDate !== date));
    recordChange();
  }

  async function addSymptom(date, symptom, intensity) {
    const saved = await addSymptomLog(date, symptom, intensity);
    setSymptomLogs((current) => [...current, saved]);
    recordChange();
  }

  async function removeSymptom(id) {
    await deleteSymptomLog(id);
    setSymptomLogs((current) => current.filter((log) => log.id !== id));
    recordChange();
  }

  return {
    options,
    energyLogs,
    symptomLogs,
    loading,
    loadError,
    changeCount,
    saveEnergy,
    removeEnergy,
    addSymptom,
    removeSymptom,
  };
}
