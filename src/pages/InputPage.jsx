import { useState, useEffect } from "react";
import { useNavigate } from "react-router-dom";
import { saveCycleData, getCycleData } from "../services/cycleService";

function InputPage() {

  const navigate = useNavigate();

  const[cycleLength, setCycleLength] = useState(28);
  const[periodLength, setPeriodLength] = useState(5);
  const[lastPeriod, setLastPeriod] = useState("");

  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState(null);

   useEffect(() => {
    async function loadCycleData() {
      try {
        const savedData = await getCycleData();

        if (savedData) {
          setCycleLength(savedData.cycleLength);
          setPeriodLength(savedData.periodLength);
          setLastPeriod(savedData.lastPeriod);
        }
      } catch (error) {
        setLoadError(error.message);
      } finally {
        setLoading(false);
      }
    }

    loadCycleData();
  }, []);

  async function handleSubmit(e) {
    e.preventDefault();

    const cycleData = {
      cycleLength,
      periodLength,
      lastPeriod
    };

    setSaving(true);
    setSaveError(null);
    try {
      await saveCycleData(cycleData);
      navigate("/");
    } catch (error) {
      setSaveError(error.message);
      setSaving(false);
    }
  }

  if (loading) {
    return <p style={{ padding: "2rem" }}>Loading...</p>;
  }

  return (
    <div style={{ padding: "2rem" }}>
      <h1>Cycle Setup</h1>

      {loadError && <p role="alert">Could not load your saved setup: {loadError}</p>}

      <form onSubmit={handleSubmit}>

      <div style={{ marginBottom: "1rem" }}>
        <label>Cycle Length (days): </label>
        <input
          type="number"
          value={cycleLength}
          onChange={(e) => setCycleLength(e.target.value)}
        />
      </div>

      <div style={{ marginBottom: "1rem" }}>
        <label>Period Length (days): </label>
        <input
          type="number"
          value={periodLength}
          onChange={(e) => setPeriodLength(e.target.value)}
        />
      </div>

      <div style={{ marginBottom: "1rem"}}>
        <label>Last Period Start Date: </label>
        <input
          type="date"
          value={lastPeriod}
          onChange={(e) => setLastPeriod(e.target.value)}
        />
      </div>

      {saveError && <p role="alert">Could not save: {saveError}</p>}

      <button type="submit" disabled={saving}>Save Cycle</button>
      </form>

    </div>
  );
}

export default InputPage;
