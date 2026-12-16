import Lean.Data.Json

/- 直接检查 Kotlin 导出的结果，不另写一份 Keel 的传播策略。
   报告不含起点。要证明结果既无遗漏也无多报，需同时检查：
   （1）补回起点后，集合对每条导出的依赖边都封闭；
   （2）报告中的每个目标都有一条从起点出发、长度有界的可达路径。
   与 Kotlin 导出规则一致，带条件的依赖边表示潜在影响。 -/
open Lean

structure Edge where
  source : String
  target : String
  deriving FromJson

inductive Reach (es : List Edge) (s : String) : String → Prop where
  | start : Reach es s s
  | step {e : Edge} : e ∈ es → Reach es s e.source → Reach es s e.target

def advance (es : List Edge) (xs : List String) : List String :=
  xs ++ es.flatMap fun e =>
    if e.source ∈ xs ∧ e.target ∉ xs then [e.target] else []

def witnesses (es : List Edge) (s : String) : Nat → List String
  | 0 => [s]
  | n + 1 =>
    let xs := witnesses es s n
    advance es xs

theorem witness_sound (es : List Edge) (s : String) (n : Nat) :
    ∀ x ∈ witnesses es s n, Reach es s x := by
  induction n with
  | zero =>
    intro x hx
    simp [witnesses] at hx
    subst x
    exact .start
  | succ n ih =>
    intro x hx
    rw [witnesses, advance, List.mem_append] at hx
    rcases hx with h | h
    · exact ih x h
    obtain ⟨e, he, hit⟩ := List.mem_flatMap.mp h
    split at hit
    · rename_i enabled
      simp at hit
      subst x
      exact .step he (ih _ enabled.1)
    · simp at hit

def valid (es : List Edge) (s : String) (ys : List String) : Bool :=
  let seen := witnesses es s ys.length
  !(ys.contains s) &&
    es.all (fun e => decide (e.source ∈ s :: ys → e.target ∈ s :: ys)) &&
    ys.all (fun y => decide (y ∈ seen))

theorem exact_if_valid (es : List Edge) (s : String) (ys : List String)
    (ok : valid es s ys = true) (x : String) :
    x ∈ ys ↔ Reach es s x ∧ x ≠ s := by
  simp only [valid, Bool.and_eq_true, Bool.not_eq_true', List.all_eq_true, decide_eq_true_eq] at ok
  obtain ⟨⟨absent, closed⟩, witnessed⟩ := ok
  constructor
  · intro h
    refine ⟨witness_sound es s ys.length x (witnessed x h), ?_⟩
    intro eq
    subst x
    simp [h] at absent
  · rintro ⟨hx, ne⟩
    have member : ∀ y, Reach es s y → y ∈ s :: ys := by
      intro y hy
      induction hy with
      | start => simp
      | step he _ ih => exact closed _ he ih
    exact (List.mem_cons.mp (member x hx)).resolve_left ne

-- 每项变化使用自己的闭包。即使目标也在直接修改集合里，该来源到它的关系仍应列出。
def obligations (direct : List String) (rows : String → List String) : List (String × String) :=
  direct.flatMap fun s => (rows s).map fun t => (s, t)

theorem keeps_changed_consumer (es : List Edge) (direct : List String) (rows : String → List String)
    (s t : String) (hs : s ∈ direct) (ok : valid es s (rows s) = true)
    (reach : Reach es s t) (ne : t ≠ s) : (s, t) ∈ obligations direct rows := by
  exact List.mem_flatMap.mpr ⟨s, hs, List.mem_map.mpr
    ⟨t, (exact_if_valid es s (rows s) ok t).mpr ⟨reach, ne⟩, rfl⟩⟩

def main (args : List String) : IO Unit := do
  let [file] := args | throw (IO.userError "expected exported capability facts file")
  let doc ← IO.ofExcept (Json.parse (← IO.FS.readFile file))
  let edges ← IO.ofExcept (doc.getObjValAs? (List Edge) "dependencyEdges")
  let rows ← IO.ofExcept ((← IO.ofExcept (doc.getObjVal? "propagationClosure")).getObj?)
  if edges.isEmpty then throw (IO.userError "empty dependency graph")
  for edge in edges do
    unless rows.contains edge.source do throw (IO.userError s!"missing closure: {edge.source}")
  for (seed, payload) in rows.toList do
    let targets : List String ← IO.ofExcept (fromJson? payload)
    unless edges.any (·.source == seed) && valid edges seed targets do
      throw (IO.userError s!"inexact propagation closure: {seed}")
  IO.println s!"OK: {rows.size} exact seed closures over {edges.length} edges"
