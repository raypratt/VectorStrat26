import { useState, useMemo, useCallback } from "react";

// ─── STATS SCHEMA ────────────────────────────────────────────────────────────
// Each stat has: key, label, category, weight, higherIsBetter, description
const STAT_SCHEMA = [
  // FUEL SCORING
  { key: "fuelMean",      label: "Fuel Avg",        category: "Fuel",    weight: 2.5, hib: true,  desc: "Mean fuel scored per match" },
  { key: "fuelStdev",     label: "Fuel StDev",       category: "Fuel",    weight: 0,   hib: false, desc: "Standard deviation of fuel scored (used for consistency calc)" },
  { key: "fuelAuto",      label: "Auto Fuel",        category: "Fuel",    weight: 1.5, hib: true,  desc: "Mean fuel scored in autonomous" },
  { key: "fuelFloor",     label: "Fuel Floor",       category: "Fuel",    weight: 2.0, hib: true,  desc: "20th percentile fuel scored (reliability floor)" },
  // TOWER / CLIMBING
  { key: "climbMean",     label: "Climb Avg (pts)",  category: "Climb",   weight: 2.0, hib: true,  desc: "Mean tower points per match (10/20/30 per level)" },
  { key: "climbConsist",  label: "Climb Consist %",  category: "Climb",   weight: 1.5, hib: true,  desc: "% of matches where robot successfully climbs any level" },
  { key: "climbMaxLevel", label: "Max Climb Lvl",    category: "Climb",   weight: 1.0, hib: true,  desc: "Highest rung consistently reached (1/2/3)" },
  // DEFENSE / DRIVING
  { key: "defenseRating", label: "Defense Rating",   category: "Defense", weight: 0.5, hib: true,  desc: "Subjective defense quality 1–5 (scout observation)" },
  { key: "foulRate",      label: "Foul Rate",        category: "Defense", weight: 1.0, hib: false, desc: "Mean penalty points given per match" },
  { key: "driveRating",   label: "Drive Skill",      category: "Drive",   weight: 1.0, hib: true,  desc: "Subjective drive team skill 1–5 (scout observation)" },
  // RELIABILITY
  { key: "breakdownRate", label: "Breakdown %",      category: "Rely",    weight: 2.0, hib: false, desc: "% of matches with mechanical/electrical failure" },
  { key: "recoverySpeed", label: "Recovery Speed",   category: "Rely",    weight: 0.5, hib: true,  desc: "Subjective recovery from tips/jams 1–5" },
];

const CATEGORIES = ["Fuel", "Climb", "Defense", "Drive", "Rely"];
const CAT_COLORS = {
  Fuel:    "#F5A623",
  Climb:   "#4FC3F7",
  Defense: "#EF5350",
  Drive:   "#66BB6A",
  Rely:    "#CE93D8",
};

// ─── SCORING ENGINE ──────────────────────────────────────────────────────────
function computeConsistency(mean, stdev) {
  if (!mean || mean === 0) return 0;
  return Math.max(0, Math.min(100, (1 - stdev / mean) * 100));
}

function computeFloor(mean, stdev) {
  // 20th percentile approximation (mean - 0.842 * stdev)
  return Math.max(0, mean - 0.842 * stdev);
}

function computePickScore(robot, weights, scenarioMode) {
  let score = 0;
  let totalWeight = 0;

  // Derived stats
  const consistency = computeConsistency(robot.fuelMean, robot.fuelStdev);
  const floor = computeFloor(robot.fuelMean, robot.fuelStdev);

  const derived = { ...robot, fuelFloor: floor };

  STAT_SCHEMA.forEach(stat => {
    if (stat.key === "fuelStdev") return; // raw input, not scored directly
    const w = weights[stat.key] ?? stat.weight;
    if (w === 0) return;

    let val = derived[stat.key] ?? 0;
    totalWeight += w;

    // Normalize based on expected ranges
    const ranges = {
      fuelMean:      [0, 360],
      fuelAuto:      [0, 50],
      fuelFloor:     [0, 300],
      climbMean:     [0, 90],
      climbConsist:  [0, 100],
      climbMaxLevel: [0, 3],
      defenseRating: [0, 5],
      foulRate:      [0, 30],
      driveRating:   [0, 5],
      breakdownRate: [0, 100],
      recoverySpeed: [0, 5],
    };

    const [lo, hi] = ranges[stat.key] || [0, 100];
    let normalized = (val - lo) / (hi - lo);
    if (!stat.hib) normalized = 1 - normalized; // invert for "lower is better"
    normalized = Math.max(0, Math.min(1, normalized));

    score += normalized * w;
  });

  // Add consistency as weighted factor
  const consistW = weights._consistency ?? 2.0;
  totalWeight += consistW;
  score += (consistency / 100) * consistW;

  // Scenario adjustments
  if (scenarioMode === "underdog") {
    // Upside-seeking: bonus for high ceiling (mean + stdev)
    const ceiling = (robot.fuelMean || 0) + (robot.fuelStdev || 0);
    score += (ceiling / 400) * 1.5;
    totalWeight += 1.5;
    // Penalize consistency weight
    score -= ((consistency / 100) * consistW * 0.5);
  } else if (scenarioMode === "protect") {
    // Floor protection: double weight on floor and consistency
    score += ((floor / 300)) * 2.0;
    totalWeight += 2.0;
    score += (consistency / 100) * 1.5;
    totalWeight += 1.5;
  }

  return totalWeight > 0 ? (score / totalWeight) * 100 : 0;
}

// ─── SAMPLE DATA ─────────────────────────────────────────────────────────────
const SAMPLE_ROBOTS = [
  { id: 1, team: "1234", nickname: "Iron Clad",    fuelMean: 150, fuelStdev: 3,  fuelAuto: 18, climbMean: 25, climbConsist: 90, climbMaxLevel: 2, defenseRating: 3, foulRate: 2,  driveRating: 4, breakdownRate: 2,  recoverySpeed: 4 },
  { id: 2, team: "5678", nickname: "Voltage Drop", fuelMean: 160, fuelStdev: 40, fuelAuto: 22, climbMean: 30, climbConsist: 60, climbMaxLevel: 3, defenseRating: 2, foulRate: 5,  driveRating: 3, breakdownRate: 15, recoverySpeed: 2 },
  { id: 3, team: "9012", nickname: "Gearheads",    fuelMean: 130, fuelStdev: 8,  fuelAuto: 15, climbMean: 30, climbConsist: 95, climbMaxLevel: 3, defenseRating: 4, foulRate: 1,  driveRating: 5, breakdownRate: 1,  recoverySpeed: 5 },
  { id: 4, team: "3456", nickname: "Spark Notes",  fuelMean: 200, fuelStdev: 60, fuelAuto: 30, climbMean: 10, climbConsist: 40, climbMaxLevel: 1, defenseRating: 1, foulRate: 12, driveRating: 2, breakdownRate: 25, recoverySpeed: 1 },
  { id: 5, team: "7890", nickname: "The Bolts",    fuelMean: 120, fuelStdev: 5,  fuelAuto: 20, climbMean: 30, climbConsist: 98, climbMaxLevel: 3, defenseRating: 5, foulRate: 1,  driveRating: 5, breakdownRate: 0,  recoverySpeed: 5 },
];

// ─── COMPONENTS ──────────────────────────────────────────────────────────────
const styles = `
  @import url('https://fonts.googleapis.com/css2?family=Bebas+Neue&family=IBM+Plex+Mono:wght@400;600&family=IBM+Plex+Sans:wght@400;500;600&display=swap');

  * { box-sizing: border-box; margin: 0; padding: 0; }

  :root {
    --bg:        #0D0F0E;
    --bg2:       #141714;
    --bg3:       #1C1F1C;
    --border:    #2A2E2A;
    --border2:   #3A3E3A;
    --text:      #D8DDD8;
    --text2:     #7A8A7A;
    --text3:     #4A5A4A;
    --accent:    #A8D878;
    --accent2:   #78B848;
    --danger:    #E85858;
    --warn:      #E8A840;
    --info:      #48A8D8;
  }

  body { background: var(--bg); color: var(--text); font-family: 'IBM Plex Sans', sans-serif; }

  .app {
    max-width: 1200px;
    margin: 0 auto;
    padding: 0 0 60px;
    min-height: 100vh;
  }

  /* HEADER */
  .header {
    border-bottom: 1px solid var(--border);
    padding: 20px 24px 16px;
    display: flex;
    align-items: flex-end;
    justify-content: space-between;
    gap: 16px;
    flex-wrap: wrap;
  }
  .header-title {
    font-family: 'Bebas Neue', sans-serif;
    font-size: 2.2rem;
    letter-spacing: 4px;
    color: var(--accent);
    line-height: 1;
  }
  .header-sub {
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.65rem;
    color: var(--text3);
    letter-spacing: 2px;
    text-transform: uppercase;
    margin-top: 4px;
  }

  /* TABS */
  .tabs {
    display: flex;
    border-bottom: 1px solid var(--border);
    padding: 0 24px;
    gap: 0;
  }
  .tab {
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.7rem;
    letter-spacing: 2px;
    text-transform: uppercase;
    padding: 12px 20px;
    border: none;
    background: none;
    color: var(--text3);
    cursor: pointer;
    border-bottom: 2px solid transparent;
    margin-bottom: -1px;
    transition: all 0.15s;
  }
  .tab:hover { color: var(--text2); }
  .tab.active { color: var(--accent); border-bottom-color: var(--accent); }

  /* SECTIONS */
  .section { padding: 20px 24px; }
  .section-title {
    font-family: 'Bebas Neue', sans-serif;
    font-size: 1.1rem;
    letter-spacing: 3px;
    color: var(--text2);
    margin-bottom: 16px;
    display: flex;
    align-items: center;
    gap: 10px;
  }
  .section-title::after {
    content: '';
    flex: 1;
    height: 1px;
    background: var(--border);
  }

  /* SCENARIO BAR */
  .scenario-bar {
    display: flex;
    gap: 8px;
    padding: 12px 24px;
    background: var(--bg2);
    border-bottom: 1px solid var(--border);
    flex-wrap: wrap;
    align-items: center;
  }
  .scenario-label {
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.65rem;
    letter-spacing: 2px;
    text-transform: uppercase;
    color: var(--text3);
    margin-right: 4px;
  }
  .scenario-btn {
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.65rem;
    letter-spacing: 1px;
    padding: 6px 14px;
    border-radius: 2px;
    border: 1px solid var(--border2);
    background: transparent;
    color: var(--text2);
    cursor: pointer;
    transition: all 0.15s;
    text-transform: uppercase;
  }
  .scenario-btn:hover { border-color: var(--accent); color: var(--accent); }
  .scenario-btn.active { background: var(--accent); color: var(--bg); border-color: var(--accent); font-weight: 600; }
  .scenario-btn.active-underdog { background: var(--danger); color: white; border-color: var(--danger); }
  .scenario-btn.active-protect { background: var(--info); color: white; border-color: var(--info); }

  /* PICKLIST TABLE */
  .picklist-table {
    width: 100%;
    border-collapse: collapse;
  }
  .picklist-table th {
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.6rem;
    letter-spacing: 2px;
    text-transform: uppercase;
    color: var(--text3);
    padding: 8px 12px;
    text-align: left;
    border-bottom: 1px solid var(--border);
    white-space: nowrap;
  }
  .picklist-table td {
    padding: 10px 12px;
    border-bottom: 1px solid var(--border);
    font-size: 0.85rem;
    vertical-align: middle;
  }
  .picklist-table tr:hover td { background: var(--bg2); }

  .rank-badge {
    font-family: 'Bebas Neue', sans-serif;
    font-size: 1.3rem;
    width: 36px;
    height: 36px;
    display: flex;
    align-items: center;
    justify-content: center;
    border-radius: 2px;
    flex-shrink: 0;
  }
  .rank-1 { background: #C8A800; color: #000; }
  .rank-2 { background: #7A8A8A; color: #000; }
  .rank-3 { background: #8A5A38; color: #fff; }
  .rank-n { background: var(--bg3); color: var(--text2); font-size: 1rem; }

  .team-num {
    font-family: 'Bebas Neue', sans-serif;
    font-size: 1.4rem;
    color: var(--accent);
    letter-spacing: 2px;
    line-height: 1;
  }
  .team-nick {
    font-size: 0.7rem;
    color: var(--text3);
    font-family: 'IBM Plex Mono', monospace;
    margin-top: 2px;
  }

  .score-bar-wrap {
    display: flex;
    align-items: center;
    gap: 10px;
    min-width: 140px;
  }
  .score-bar-bg {
    flex: 1;
    height: 6px;
    background: var(--bg3);
    border-radius: 3px;
    overflow: hidden;
  }
  .score-bar-fill {
    height: 100%;
    border-radius: 3px;
    transition: width 0.4s ease;
  }
  .score-val {
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.8rem;
    font-weight: 600;
    min-width: 38px;
    text-align: right;
  }

  .consist-pill {
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.72rem;
    font-weight: 600;
    padding: 3px 8px;
    border-radius: 2px;
  }

  .stat-mini {
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.75rem;
    color: var(--text2);
  }
  .stat-mini span { color: var(--text); }

  .flag {
    font-size: 0.6rem;
    font-family: 'IBM Plex Mono', monospace;
    padding: 2px 6px;
    border-radius: 2px;
    letter-spacing: 1px;
    text-transform: uppercase;
  }
  .flag-warn { background: rgba(232,168,64,0.15); color: var(--warn); border: 1px solid rgba(232,168,64,0.3); }
  .flag-danger { background: rgba(232,88,88,0.15); color: var(--danger); border: 1px solid rgba(232,88,88,0.3); }
  .flag-good { background: rgba(168,216,120,0.15); color: var(--accent); border: 1px solid rgba(168,216,120,0.3); }

  /* ENTRY FORM */
  .robot-grid {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
    gap: 16px;
  }
  .robot-card {
    background: var(--bg2);
    border: 1px solid var(--border);
    border-radius: 4px;
    overflow: hidden;
  }
  .robot-card-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 10px 14px;
    background: var(--bg3);
    border-bottom: 1px solid var(--border);
  }
  .robot-card-title {
    font-family: 'Bebas Neue', sans-serif;
    font-size: 1.1rem;
    letter-spacing: 2px;
    color: var(--accent);
  }
  .robot-card-body {
    padding: 12px 14px;
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 8px;
  }
  .field-group { display: flex; flex-direction: column; gap: 3px; }
  .field-label {
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.58rem;
    letter-spacing: 1.5px;
    text-transform: uppercase;
    color: var(--text3);
  }
  .field-input {
    background: var(--bg);
    border: 1px solid var(--border);
    border-radius: 2px;
    color: var(--text);
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.8rem;
    padding: 5px 8px;
    width: 100%;
    transition: border-color 0.15s;
  }
  .field-input:focus { outline: none; border-color: var(--accent2); }
  .field-input.full { grid-column: 1 / -1; }

  .cat-divider {
    grid-column: 1 / -1;
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.58rem;
    letter-spacing: 2px;
    text-transform: uppercase;
    color: var(--text3);
    padding: 4px 0 2px;
    border-bottom: 1px solid var(--border);
    margin-top: 4px;
  }

  .btn {
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.7rem;
    letter-spacing: 2px;
    text-transform: uppercase;
    padding: 8px 18px;
    border-radius: 2px;
    border: 1px solid currentColor;
    cursor: pointer;
    background: transparent;
    transition: all 0.15s;
  }
  .btn-accent { color: var(--accent); }
  .btn-accent:hover { background: rgba(168,216,120,0.1); }
  .btn-danger { color: var(--danger); }
  .btn-danger:hover { background: rgba(232,88,88,0.1); }
  .btn-solid { background: var(--accent); color: var(--bg); border-color: var(--accent); font-weight: 600; }
  .btn-solid:hover { background: var(--accent2); }

  /* WEIGHTS PANEL */
  .weights-grid {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
    gap: 12px;
  }
  .weight-row {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 8px 0;
    border-bottom: 1px solid var(--border);
  }
  .weight-label { flex: 1; font-size: 0.78rem; color: var(--text2); }
  .weight-desc { font-size: 0.65rem; color: var(--text3); margin-top: 2px; font-family: 'IBM Plex Mono', monospace; }
  .weight-input {
    width: 54px;
    background: var(--bg);
    border: 1px solid var(--border);
    border-radius: 2px;
    color: var(--accent);
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.8rem;
    padding: 4px 6px;
    text-align: center;
  }
  .weight-input:focus { outline: none; border-color: var(--accent2); }

  .cat-header {
    font-family: 'Bebas Neue', sans-serif;
    font-size: 1rem;
    letter-spacing: 3px;
    margin-bottom: 8px;
    margin-top: 4px;
  }

  /* COMPARISON */
  .compare-grid {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
    gap: 12px;
    margin-bottom: 20px;
  }
  .compare-card {
    background: var(--bg2);
    border: 1px solid var(--border);
    border-radius: 4px;
    padding: 14px;
    cursor: pointer;
    transition: border-color 0.15s;
  }
  .compare-card:hover { border-color: var(--border2); }
  .compare-card.selected { border-color: var(--accent); background: rgba(168,216,120,0.05); }

  .advice-box {
    background: var(--bg2);
    border: 1px solid var(--border);
    border-left: 3px solid var(--accent);
    border-radius: 2px;
    padding: 14px 16px;
    font-size: 0.83rem;
    line-height: 1.6;
    color: var(--text2);
    margin-top: 16px;
  }
  .advice-box strong { color: var(--text); }

  .empty-state {
    text-align: center;
    padding: 60px 20px;
    font-family: 'IBM Plex Mono', monospace;
    font-size: 0.75rem;
    color: var(--text3);
    letter-spacing: 2px;
  }
`;

// ─── HELPERS ─────────────────────────────────────────────────────────────────
function getConsistColor(c) {
  if (c >= 90) return "#A8D878";
  if (c >= 75) return "#E8A840";
  return "#E85858";
}

function getFlags(robot) {
  const flags = [];
  const consist = computeConsistency(robot.fuelMean, robot.fuelStdev);
  if (consist < 70) flags.push({ label: "INCONSISTENT", type: "danger" });
  if (robot.breakdownRate > 15) flags.push({ label: "BREAKDOWN RISK", type: "danger" });
  if (robot.foulRate > 8) flags.push({ label: "FOUL PRONE", type: "warn" });
  if (robot.climbConsist >= 90 && robot.climbMaxLevel >= 3) flags.push({ label: "TRAVERSAL RP", type: "good" });
  if (robot.fuelMean >= 360) flags.push({ label: "SUPERCHARGED", type: "good" });
  if (robot.fuelAuto >= 20) flags.push({ label: "STRONG AUTO", type: "good" });
  return flags;
}

const emptyRobot = () => ({
  id: Date.now(),
  team: "", nickname: "",
  fuelMean: "", fuelStdev: "", fuelAuto: "",
  climbMean: "", climbConsist: "", climbMaxLevel: "",
  defenseRating: "", foulRate: "",
  driveRating: "", breakdownRate: "", recoverySpeed: "",
});

// ─── MAIN APP ─────────────────────────────────────────────────────────────────
export default function App() {
  const [tab, setTab] = useState("picklist");
  const [scenario, setScenario] = useState("balanced");
  const [robots, setRobots] = useState(SAMPLE_ROBOTS);
  const [editingRobot, setEditingRobot] = useState(null);
  const [weights, setWeights] = useState(() => {
    const w = { _consistency: 2.0 };
    STAT_SCHEMA.forEach(s => { w[s.key] = s.weight; });
    return w;
  });
  const [selectedForCompare, setSelectedForCompare] = useState([]);

  // Ranked robots
  const ranked = useMemo(() => {
    return [...robots]
      .map(r => ({ ...r, pickScore: computePickScore(r, weights, scenario) }))
      .sort((a, b) => b.pickScore - a.pickScore);
  }, [robots, weights, scenario]);

  const updateRobot = useCallback((id, field, val) => {
    setRobots(prev => prev.map(r => r.id === id ? { ...r, [field]: val === "" ? "" : isNaN(val) ? val : parseFloat(val) } : r));
  }, []);

  const addRobot = () => {
    const r = emptyRobot();
    setRobots(prev => [...prev, r]);
    setEditingRobot(r.id);
  };

  const deleteRobot = (id) => setRobots(prev => prev.filter(r => r.id !== id));

  const toggleCompare = (id) => {
    setSelectedForCompare(prev =>
      prev.includes(id) ? prev.filter(x => x !== id) : prev.length < 4 ? [...prev, id] : prev
    );
  };

  // Compare robots
  const compareRobots = robots.filter(r => selectedForCompare.includes(r.id));

  // Advice generator
  const getAdvice = () => {
    if (compareRobots.length < 2) return null;
    const scored = compareRobots.map(r => ({
      ...r,
      score: computePickScore(r, weights, scenario),
      consist: computeConsistency(r.fuelMean, r.fuelStdev),
      floor: computeFloor(r.fuelMean, r.fuelStdev),
    })).sort((a, b) => b.score - a.score);

    const best = scored[0];
    const second = scored[1];
    const scoreDiff = best.score - second.score;
    const consistDiff = best.consist - second.consist;

    let advice = `In a <strong>${scenario}</strong> scenario, Team <strong>${best.team}</strong> (${best.nickname}) ranks highest with a pick score of <strong>${best.score.toFixed(1)}</strong>. `;

    if (scoreDiff < 5) {
      advice += `The margin over Team ${second.team} is tight (${scoreDiff.toFixed(1)} pts) — this is a judgment call. `;
    }

    if (best.consist < 75) {
      advice += `⚠️ However, ${best.team}'s consistency is only ${best.consist.toFixed(0)}% — expect significant match-to-match variance. `;
    }

    if (scenario === "underdog" && scored.find(r => r.fuelStdev > 35)) {
      const highVar = scored.find(r => r.fuelStdev > 35);
      advice += `For an upset bid, Team ${highVar.team}'s high variance (σ=${highVar.fuelStdev}) gives ceiling potential. `;
    }

    if (scenario === "protect") {
      advice += `Floor scores: ${scored.map(r => `${r.team}: ${r.floor.toFixed(0)}`).join(" | ")}. Pick the highest floor.`;
    }

    return advice;
  };

  return (
    <>
      <style>{styles}</style>
      <div className="app">
        {/* HEADER */}
        <div className="header">
          <div>
            <div className="header-title">REBUILT™ PICK LIST</div>
            <div className="header-sub">FRC 2026 · Alliance Selection Calculator</div>
          </div>
          <div style={{ display: "flex", gap: 8, alignItems: "center" }}>
            <span style={{ fontFamily: "'IBM Plex Mono'", fontSize: "0.65rem", color: "var(--text3)", letterSpacing: 2 }}>
              {robots.length} TEAMS SCOUTED
            </span>
          </div>
        </div>

        {/* SCENARIO BAR */}
        <div className="scenario-bar">
          <span className="scenario-label">Scenario:</span>
          {[
            { key: "balanced",  label: "Balanced",       cls: "" },
            { key: "protect",   label: "Protect Lead",   cls: "active-protect" },
            { key: "underdog",  label: "Upset Mode",     cls: "active-underdog" },
          ].map(s => (
            <button
              key={s.key}
              className={`scenario-btn ${scenario === s.key ? (s.cls || "active") : ""}`}
              onClick={() => setScenario(s.key)}
            >
              {s.label}
            </button>
          ))}
          <span style={{ marginLeft: "auto", fontFamily: "'IBM Plex Mono'", fontSize: "0.62rem", color: "var(--text3)" }}>
            {scenario === "balanced" && "Equal weight on mean, consistency, and floor"}
            {scenario === "protect" && "Prioritizes reliability floor — minimize bad matches"}
            {scenario === "underdog" && "Seeks high ceiling — accepts variance for upset potential"}
          </span>
        </div>

        {/* TABS */}
        <div className="tabs">
          {[["picklist","Pick List"],["entry","Team Entry"],["weights","Weights"],["compare","Compare"]].map(([k,l]) => (
            <button key={k} className={`tab ${tab === k ? "active" : ""}`} onClick={() => setTab(k)}>{l}</button>
          ))}
        </div>

        {/* ── TAB: PICK LIST ─────────────────────────────────────────── */}
        {tab === "picklist" && (
          <div className="section">
            {ranked.length === 0 ? (
              <div className="empty-state">NO TEAMS ENTERED — GO TO TEAM ENTRY</div>
            ) : (
              <table className="picklist-table">
                <thead>
                  <tr>
                    <th>#</th>
                    <th>Team</th>
                    <th>Pick Score</th>
                    <th>Fuel Avg</th>
                    <th>Consistency</th>
                    <th>Floor (P20)</th>
                    <th>Climb</th>
                    <th>Flags</th>
                  </tr>
                </thead>
                <tbody>
                  {ranked.map((r, i) => {
                    const consist = computeConsistency(r.fuelMean, r.fuelStdev);
                    const floor = computeFloor(r.fuelMean, r.fuelStdev);
                    const flags = getFlags(r);
                    const pct = Math.min(100, r.pickScore);
                    const rankCls = i === 0 ? "rank-1" : i === 1 ? "rank-2" : i === 2 ? "rank-3" : "rank-n";
                    return (
                      <tr key={r.id}>
                        <td>
                          <div className={`rank-badge ${rankCls}`}>{i + 1}</div>
                        </td>
                        <td>
                          <div className="team-num">{r.team || "—"}</div>
                          <div className="team-nick">{r.nickname || "unnamed"}</div>
                        </td>
                        <td>
                          <div className="score-bar-wrap">
                            <div className="score-bar-bg">
                              <div className="score-bar-fill" style={{
                                width: pct + "%",
                                background: `hsl(${pct * 1.2}, 70%, 55%)`
                              }} />
                            </div>
                            <span className="score-val" style={{ color: `hsl(${pct * 1.2}, 70%, 60%)` }}>
                              {r.pickScore.toFixed(1)}
                            </span>
                          </div>
                        </td>
                        <td>
                          <div className="stat-mini"><span>{r.fuelMean || 0}</span> pts</div>
                          <div className="stat-mini" style={{ color: "var(--text3)" }}>σ={r.fuelStdev || 0}</div>
                        </td>
                        <td>
                          <span className="consist-pill" style={{
                            background: `${getConsistColor(consist)}22`,
                            color: getConsistColor(consist),
                            border: `1px solid ${getConsistColor(consist)}44`,
                          }}>
                            {consist.toFixed(0)}%
                          </span>
                        </td>
                        <td>
                          <div className="stat-mini"><span>{floor.toFixed(0)}</span> pts</div>
                        </td>
                        <td>
                          <div className="stat-mini"><span>{r.climbMean || 0}</span> avg</div>
                          <div className="stat-mini">{r.climbConsist || 0}% success</div>
                        </td>
                        <td>
                          <div style={{ display: "flex", flexWrap: "wrap", gap: 4 }}>
                            {flags.map((f, fi) => (
                              <span key={fi} className={`flag flag-${f.type}`}>{f.label}</span>
                            ))}
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            )}
          </div>
        )}

        {/* ── TAB: TEAM ENTRY ────────────────────────────────────────── */}
        {tab === "entry" && (
          <div className="section">
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 16 }}>
              <div className="section-title" style={{ margin: 0 }}>Team Data Entry</div>
              <button className="btn btn-solid" onClick={addRobot}>+ Add Team</button>
            </div>

            {/* Stats to track guide */}
            <div style={{ background: "var(--bg2)", border: "1px solid var(--border)", borderLeft: "3px solid var(--info)", borderRadius: 2, padding: "12px 16px", marginBottom: 20, fontSize: "0.78rem", lineHeight: 1.7, color: "var(--text2)" }}>
              <div style={{ fontFamily: "'Bebas Neue'", letterSpacing: 3, color: "var(--info)", marginBottom: 6, fontSize: "0.9rem" }}>📋 WHAT TO SCOUT — TRACK THESE EVERY MATCH</div>
              <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fill, minmax(260px, 1fr))", gap: "4px 20px" }}>
                {[
                  ["Fuel scored (count)", "Count every ball that enters the Hub"],
                  ["Auto fuel separate", "Track auto period independently"],
                  ["Climb level achieved", "0=none, 1/2/3 = rung level"],
                  ["Climb success/fail", "Did they attempt? Did they succeed?"],
                  ["Fouls received", "Count yellow cards, penalties given"],
                  ["Breakdown / disable", "Any match where robot stopped moving"],
                  ["Defense rating 1–5", "How effective was their defense?"],
                  ["Drive skill 1–5", "Smoothness, awareness, recovery from tips"],
                ].map(([k, v]) => (
                  <div key={k} style={{ display: "flex", gap: 6 }}>
                    <span style={{ color: "var(--accent)", fontFamily: "'IBM Plex Mono'", fontSize: "0.7rem", minWidth: 6 }}>›</span>
                    <span><strong style={{ color: "var(--text)" }}>{k}:</strong> {v}</span>
                  </div>
                ))}
              </div>
              <div style={{ marginTop: 10, fontFamily: "'IBM Plex Mono'", fontSize: "0.65rem", color: "var(--text3)", letterSpacing: 1 }}>
                Enter per-match data in your scouting app → compute mean + stdev before alliance selection → enter here
              </div>
            </div>

            <div className="robot-grid">
              {robots.map(r => (
                <div key={r.id} className="robot-card">
                  <div className="robot-card-header">
                    <div className="robot-card-title">
                      {r.team ? `#${r.team}` : "NEW TEAM"} {r.nickname ? `· ${r.nickname}` : ""}
                    </div>
                    <button className="btn btn-danger" style={{ padding: "4px 10px", fontSize: "0.6rem" }}
                      onClick={() => deleteRobot(r.id)}>✕</button>
                  </div>
                  <div className="robot-card-body">
                    <div className="field-group" style={{ gridColumn: "1/-1" }}>
                      <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 8 }}>
                        <div className="field-group">
                          <label className="field-label">Team #</label>
                          <input className="field-input" value={r.team} onChange={e => updateRobot(r.id, "team", e.target.value)} placeholder="e.g. 2846" />
                        </div>
                        <div className="field-group">
                          <label className="field-label">Nickname</label>
                          <input className="field-input" value={r.nickname} onChange={e => updateRobot(r.id, "nickname", e.target.value)} placeholder="e.g. Iron Clad" />
                        </div>
                      </div>
                    </div>

                    <div className="cat-divider" style={{ color: CAT_COLORS.Fuel }}>⬡ Fuel Scoring</div>
                    <div className="field-group">
                      <label className="field-label">Fuel Mean (avg/match)</label>
                      <input className="field-input" type="number" value={r.fuelMean} onChange={e => updateRobot(r.id, "fuelMean", e.target.value)} placeholder="e.g. 150" />
                    </div>
                    <div className="field-group">
                      <label className="field-label">Fuel StDev</label>
                      <input className="field-input" type="number" value={r.fuelStdev} onChange={e => updateRobot(r.id, "fuelStdev", e.target.value)} placeholder="e.g. 12" />
                    </div>
                    <div className="field-group">
                      <label className="field-label">Auto Fuel (avg)</label>
                      <input className="field-input" type="number" value={r.fuelAuto} onChange={e => updateRobot(r.id, "fuelAuto", e.target.value)} placeholder="e.g. 18" />
                    </div>
                    <div className="field-group">
                      <label className="field-label" style={{ color: "var(--text2)" }}>
                        Consistency: {r.fuelMean && r.fuelStdev ? computeConsistency(r.fuelMean, r.fuelStdev).toFixed(0) + "%" : "—"}
                      </label>
                      <div style={{ fontFamily: "'IBM Plex Mono'", fontSize: "0.65rem", color: "var(--text3)", padding: "6px 0" }}>
                        Floor P20: {r.fuelMean && r.fuelStdev ? computeFloor(r.fuelMean, r.fuelStdev).toFixed(0) + " pts" : "—"}
                      </div>
                    </div>

                    <div className="cat-divider" style={{ color: CAT_COLORS.Climb }}>⬡ Tower / Climb</div>
                    <div className="field-group">
                      <label className="field-label">Climb Avg (pts)</label>
                      <input className="field-input" type="number" value={r.climbMean} onChange={e => updateRobot(r.id, "climbMean", e.target.value)} placeholder="e.g. 25" />
                    </div>
                    <div className="field-group">
                      <label className="field-label">Climb Success %</label>
                      <input className="field-input" type="number" value={r.climbConsist} onChange={e => updateRobot(r.id, "climbConsist", e.target.value)} placeholder="e.g. 85" />
                    </div>
                    <div className="field-group">
                      <label className="field-label">Max Climb Level (1–3)</label>
                      <input className="field-input" type="number" min="0" max="3" value={r.climbMaxLevel} onChange={e => updateRobot(r.id, "climbMaxLevel", e.target.value)} placeholder="1/2/3" />
                    </div>

                    <div className="cat-divider" style={{ color: CAT_COLORS.Defense }}>⬡ Defense / Fouls</div>
                    <div className="field-group">
                      <label className="field-label">Defense Rating (1–5)</label>
                      <input className="field-input" type="number" min="0" max="5" value={r.defenseRating} onChange={e => updateRobot(r.id, "defenseRating", e.target.value)} />
                    </div>
                    <div className="field-group">
                      <label className="field-label">Foul Rate (pts/match)</label>
                      <input className="field-input" type="number" value={r.foulRate} onChange={e => updateRobot(r.id, "foulRate", e.target.value)} placeholder="e.g. 3" />
                    </div>

                    <div className="cat-divider" style={{ color: CAT_COLORS.Rely }}>⬡ Reliability</div>
                    <div className="field-group">
                      <label className="field-label">Breakdown Rate %</label>
                      <input className="field-input" type="number" value={r.breakdownRate} onChange={e => updateRobot(r.id, "breakdownRate", e.target.value)} placeholder="e.g. 5" />
                    </div>
                    <div className="field-group">
                      <label className="field-label">Drive Skill (1–5)</label>
                      <input className="field-input" type="number" min="0" max="5" value={r.driveRating} onChange={e => updateRobot(r.id, "driveRating", e.target.value)} />
                    </div>
                  </div>
                </div>
              ))}
            </div>
          </div>
        )}

        {/* ── TAB: WEIGHTS ───────────────────────────────────────────── */}
        {tab === "weights" && (
          <div className="section">
            <div style={{ background: "var(--bg2)", border: "1px solid var(--border)", borderLeft: "3px solid var(--warn)", borderRadius: 2, padding: "10px 14px", marginBottom: 20, fontSize: "0.75rem", color: "var(--text2)", fontFamily: "'IBM Plex Mono'" }}>
              Adjust weights to match your alliance strategy. 0 = ignore this stat. Higher = more influence on pick score.
            </div>
            <div className="weights-grid">
              {CATEGORIES.map(cat => {
                const catStats = STAT_SCHEMA.filter(s => s.category === cat);
                return (
                  <div key={cat}>
                    <div className="cat-header" style={{ color: CAT_COLORS[cat] }}>{cat}</div>
                    {catStats.map(stat => (
                      <div key={stat.key} className="weight-row">
                        <div className="weight-label">
                          <div>{stat.label}</div>
                          <div className="weight-desc">{stat.desc}</div>
                        </div>
                        <input
                          className="weight-input"
                          type="number"
                          min="0" max="5" step="0.5"
                          value={weights[stat.key] ?? stat.weight}
                          onChange={e => setWeights(w => ({ ...w, [stat.key]: parseFloat(e.target.value) || 0 }))}
                        />
                      </div>
                    ))}
                    {cat === "Fuel" && (
                      <div className="weight-row">
                        <div className="weight-label">
                          <div>Consistency Score</div>
                          <div className="weight-desc">1 - (σ/μ) derived from mean+stdev</div>
                        </div>
                        <input
                          className="weight-input"
                          type="number" min="0" max="5" step="0.5"
                          value={weights._consistency ?? 2.0}
                          onChange={e => setWeights(w => ({ ...w, _consistency: parseFloat(e.target.value) || 0 }))}
                        />
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          </div>
        )}

        {/* ── TAB: COMPARE ───────────────────────────────────────────── */}
        {tab === "compare" && (
          <div className="section">
            <div className="section-title">Select Up to 4 Teams to Compare</div>
            <div className="compare-grid">
              {ranked.map((r, i) => (
                <div
                  key={r.id}
                  className={`compare-card ${selectedForCompare.includes(r.id) ? "selected" : ""}`}
                  onClick={() => toggleCompare(r.id)}
                >
                  <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start" }}>
                    <div>
                      <div className="team-num">{r.team || "—"}</div>
                      <div className="team-nick">{r.nickname}</div>
                    </div>
                    <div className={`rank-badge ${i === 0 ? "rank-1" : i === 1 ? "rank-2" : i === 2 ? "rank-3" : "rank-n"}`}>{i + 1}</div>
                  </div>
                  <div style={{ marginTop: 10, display: "flex", flexDirection: "column", gap: 4 }}>
                    {[
                      ["Score", r.pickScore.toFixed(1)],
                      ["Fuel", `${r.fuelMean || 0} avg`],
                      ["Consist", `${computeConsistency(r.fuelMean, r.fuelStdev).toFixed(0)}%`],
                      ["Floor", `${computeFloor(r.fuelMean, r.fuelStdev).toFixed(0)} pts`],
                    ].map(([k, v]) => (
                      <div key={k} style={{ display: "flex", justifyContent: "space-between", fontSize: "0.72rem" }}>
                        <span style={{ color: "var(--text3)", fontFamily: "'IBM Plex Mono'" }}>{k}</span>
                        <span style={{ color: "var(--text)", fontFamily: "'IBM Plex Mono'", fontWeight: 600 }}>{v}</span>
                      </div>
                    ))}
                  </div>
                </div>
              ))}
            </div>

            {compareRobots.length >= 2 && (() => {
              const scored = compareRobots.map(r => ({
                ...r,
                score: computePickScore(r, weights, scenario),
                consist: computeConsistency(r.fuelMean, r.fuelStdev),
                floor: computeFloor(r.fuelMean, r.fuelStdev),
              })).sort((a, b) => b.score - a.score);

              return (
                <>
                  <div style={{ overflowX: "auto" }}>
                    <table className="picklist-table" style={{ minWidth: 500 }}>
                      <thead>
                        <tr>
                          <th>Metric</th>
                          {scored.map(r => <th key={r.id} style={{ color: "var(--accent)" }}>#{r.team}</th>)}
                        </tr>
                      </thead>
                      <tbody>
                        {[
                          ["Pick Score", r => r.score.toFixed(1)],
                          ["Fuel Mean", r => r.fuelMean || 0],
                          ["Fuel σ", r => r.fuelStdev || 0],
                          ["Auto Fuel", r => r.fuelAuto || 0],
                          ["Consistency", r => r.consist.toFixed(0) + "%"],
                          ["Floor P20", r => r.floor.toFixed(0) + " pts"],
                          ["Climb Avg", r => (r.climbMean || 0) + " pts"],
                          ["Climb Success", r => (r.climbConsist || 0) + "%"],
                          ["Breakdown %", r => (r.breakdownRate || 0) + "%"],
                          ["Foul Rate", r => (r.foulRate || 0) + " pts"],
                        ].map(([label, fn]) => {
                          const vals = scored.map(r => fn(r));
                          return (
                            <tr key={label}>
                              <td style={{ fontFamily: "'IBM Plex Mono'", fontSize: "0.72rem", color: "var(--text3)" }}>{label}</td>
                              {scored.map((r, i) => (
                                <td key={r.id} style={{ fontFamily: "'IBM Plex Mono'", fontSize: "0.8rem", fontWeight: i === 0 ? 600 : 400, color: i === 0 ? "var(--accent)" : "var(--text2)" }}>
                                  {fn(r)}
                                </td>
                              ))}
                            </tr>
                          );
                        })}
                      </tbody>
                    </table>
                  </div>
                  <div className="advice-box" dangerouslySetInnerHTML={{ __html: "🎯 " + getAdvice() }} />
                </>
              );
            })()}

            {compareRobots.length < 2 && (
              <div className="empty-state">SELECT AT LEAST 2 TEAMS ABOVE TO COMPARE</div>
            )}
          </div>
        )}
      </div>
    </>
  );
}
