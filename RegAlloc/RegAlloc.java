/**
 * COSC 4400 - Project 9
 * Register allocation: liveness analysis, interference graph, and graph
 * colouring with iterated (conservative) register coalescing and spilling.
 * See MCIJ2e Chapters 10 and 11.
 * @authors Michael Pogorelec
 * Instructor Dr. Brylow
 * TA-BOT:MAILTO michael.pogorelec@marquette.edu
 */
package RegAlloc;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.TreeSet;

import Assem.Instr;
import Assem.LABEL;
import Assem.MOVE;
import Assem.OPER;
import Riscv.RiscvFrame;
import Temp.Label;
import Temp.Temp;

public class RegAlloc
{
    /* Experimental switches (see the tuning notes); the defaults are the
     * variant that reproduces the reference output. */
    static final String WL     = System.getProperty("ra.wl", "tree");
    static final String INIT   = System.getProperty("ra.init", "appear");
    static final String SPILL  = System.getProperty("ra.spill", "cost");
    static final String COLOR  = System.getProperty("ra.color", "first");
    static final boolean DEBUG = System.getProperty("ra.debug") != null;
    static final String MOVES  = System.getProperty("ra.moves", "first");

    private final RiscvFrame frame;
    private List<Instr> code;

    /** The register (a precoloured temp) chosen for each temp. */
    public final HashMap<Temp, Temp> color = new HashMap<Temp, Temp>();

    private final Temp[] colors;     // the K allocatable registers, in order
    private final int K;
    private final int regLimit;      // temps numbered below this are registers

    public RegAlloc(RiscvFrame frame, List<Instr> code)
    {
	this.frame = frame;
	this.code = code;
	this.colors = frame.colorRegs();
	this.K = colors.length - Integer.getInteger("ra.kdrop", 0);
	int limit = 0;
	for (Temp r : frame.allRegs())
	    limit = Math.max(limit, r.number() + 1);
	limit = Math.max(limit, frame.FP().number() + 1);
	this.regLimit = limit;
    }

    /** The instructions after allocation (spill code added, redundant
     *  moves removed); color maps every temp to its register. */
    public List<Instr> instrs() { return code; }

    /* ------------------------------------------------------------------ */
    /* An ordered set of node numbers with a selectable "pick" order       */
    /* ------------------------------------------------------------------ */

    private static class NodeSet
    {
	private final java.util.Set<Integer> set;
	private final String mode;
	NodeSet(String mode)
	{
	    this.mode = mode;
	    if (mode.equals("tree") || mode.equals("treelast"))
		set = new TreeSet<Integer>();
	    else if (mode.startsWith("hash")) set = new HashSet<Integer>();
	    else set = new LinkedHashSet<Integer>();
	}
	boolean add(int n)        { return set.add(n); }
	boolean remove(int n)     { return set.remove(n); }
	boolean contains(int n)   { return set.contains(n); }
	boolean isEmpty()         { return set.isEmpty(); }
	int pick()
	{
	    if (mode.equals("lifo") || mode.equals("treelast"))
	    {
		int last = -1;
		for (int n : set) last = n;
		return last;
	    }
	    return set.iterator().next();
	}
	java.util.Set<Integer> raw() { return set; }
    }

    /* ------------------------------------------------------------------ */
    /* Per-round state                                                     */
    /* ------------------------------------------------------------------ */

    private int N;
    private boolean[] seen;
    private LinkedHashSet<Integer>[] adjList;
    private HashSet<Long> adjSet;
    private int[] degree;
    private int[] alias;
    private Temp[] col;
    private boolean[] coalesced, onStack, spilledFlag, coloredFlag;
    private LinkedHashSet<Instr>[] moveList;
    private LinkedHashSet<Instr> worklistMoves, activeMoves;
    private int[] useDefCount;
    private NodeSet simplifyWL, freezeWL, spillWL;
    private LinkedList<Integer> selectStack;
    private ArrayList<Integer> spilledNodes;

    private boolean pre(int n) { return n < regLimit; }

    private long key(int u, int v) { return ((long) u) * N + v; }

    /* ------------------------------------------------------------------ */
    /* Liveness                                                            */
    /* ------------------------------------------------------------------ */

    private BitSet[] liveOut;

    private void liveness()
    {
	int n = code.size();
	Instr[] ins = code.toArray(new Instr[0]);
	HashMap<Label, Integer> where = new HashMap<Label, Integer>();
	for (int i = 0; i < n; i++)
	    if (ins[i] instanceof LABEL)
		where.put(((LABEL) ins[i]).label, i);

	int[][] succ = new int[n][];
	for (int i = 0; i < n; i++)
	{
	    ArrayList<Integer> s = new ArrayList<Integer>();
	    Instr in = ins[i];
	    if (in.jumps != null && !in.jumps.isEmpty())
	    {
		for (Label l : in.jumps)
		{
		    Integer t = where.get(l);
		    if (t != null) s.add(t);
		}
	    }
	    else if (i + 1 < n)
		s.add(i + 1);
	    succ[i] = new int[s.size()];
	    for (int k = 0; k < succ[i].length; k++) succ[i][k] = s.get(k);
	}

	BitSet[] liveIn = new BitSet[n];
	liveOut = new BitSet[n];
	BitSet[] use = new BitSet[n], def = new BitSet[n];
	for (int i = 0; i < n; i++)
	{
	    liveIn[i] = new BitSet();
	    liveOut[i] = new BitSet();
	    use[i] = new BitSet();
	    def[i] = new BitSet();
	    if (ins[i].use != null)
		for (Temp t : ins[i].use) use[i].set(t.number());
	    if (ins[i].def != null)
		for (Temp t : ins[i].def) def[i].set(t.number());
	}

	boolean changed = true;
	while (changed)
	{
	    changed = false;
	    for (int i = n - 1; i >= 0; i--)
	    {
		BitSet out = new BitSet();
		for (int s : succ[i]) out.or(liveIn[s]);
		BitSet in = (BitSet) out.clone();
		in.andNot(def[i]);
		in.or(use[i]);
		if (!out.equals(liveOut[i]) || !in.equals(liveIn[i]))
		{
		    liveOut[i] = out;
		    liveIn[i] = in;
		    changed = true;
		}
	    }
	}
    }

    /* ------------------------------------------------------------------ */
    /* Interference graph (Build)                                          */
    /* ------------------------------------------------------------------ */

    private void addEdge(int u, int v)
    {
	if (u == v || adjSet.contains(key(u, v))) return;
	adjSet.add(key(u, v));
	adjSet.add(key(v, u));
	if (!pre(u)) { adjList[u].add(v); degree[u]++; }
	if (!pre(v)) { adjList[v].add(u); degree[v]++; }
    }

    @SuppressWarnings("unchecked")
    private void build()
    {
	N = Temp.count();
	seen = new boolean[N];
	adjList = new LinkedHashSet[N];
	moveList = new LinkedHashSet[N];
	for (int i = 0; i < N; i++)
	{
	    adjList[i] = new LinkedHashSet<Integer>();
	    moveList[i] = new LinkedHashSet<Instr>();
	}
	adjSet = new HashSet<Long>();
	degree = new int[N];
	alias = new int[N];
	col = new Temp[N];
	coalesced = new boolean[N];
	onStack = new boolean[N];
	spilledFlag = new boolean[N];
	coloredFlag = new boolean[N];
	useDefCount = new int[N];
	worklistMoves = new LinkedHashSet<Instr>();
	activeMoves = new LinkedHashSet<Instr>();
	for (int i = 0; i < N; i++) alias[i] = i;
	for (int i = 0; i < regLimit && i < N; i++)
	{
	    col[i] = Temp.forNumber(i);
	    degree[i] = Integer.MAX_VALUE / 2;
	}

	liveness();

	int n = code.size();
	// Basic blocks: a block starts at a label, and ends at a jump.
	int start = 0;
	ArrayList<int[]> blocks = new ArrayList<int[]>();
	for (int i = 0; i < n; i++)
	{
	    Instr in = code.get(i);
	    if (in instanceof LABEL && i > start)
	    {
		blocks.add(new int[] { start, i - 1 });
		start = i;
	    }
	    if (in.jumps != null && !in.jumps.isEmpty())
	    {
		blocks.add(new int[] { start, i });
		start = i + 1;
	    }
	}
	if (start < n) blocks.add(new int[] { start, n - 1 });

	for (int i = 0; i < n; i++)
	{
	    Instr in = code.get(i);
	    if (in.use != null) for (Temp t : in.use)
	    { seen[t.number()] = true; useDefCount[t.number()]++; }
	    if (in.def != null) for (Temp t : in.def)
	    { seen[t.number()] = true; useDefCount[t.number()]++; }
	}

	for (int[] b : blocks)
	{
	    BitSet live = (BitSet) liveOut[b[1]].clone();
	    for (int i = b[1]; i >= b[0]; i--)
	    {
		Instr in = code.get(i);
		if (in instanceof MOVE)
		{
		    if (in.use != null) for (Temp t : in.use)
			live.clear(t.number());
		    for (Temp t : in.def) moveList[t.number()].add(in);
		    for (Temp t : in.use) moveList[t.number()].add(in);
		    worklistMoves.add(in);
		}
		if (in.def != null) for (Temp t : in.def)
		    live.set(t.number());
		if (in.def != null) for (Temp d : in.def)
		    for (int l = live.nextSetBit(0); l >= 0;
			 l = live.nextSetBit(l + 1))
			addEdge(l, d.number());
		if (in.def != null) for (Temp t : in.def)
		    live.clear(t.number());
		if (in.use != null) for (Temp t : in.use)
		    live.set(t.number());
	    }
	}
    }

    /* ------------------------------------------------------------------ */
    /* Worklists                                                           */
    /* ------------------------------------------------------------------ */

    private LinkedHashSet<Instr> nodeMoves(int n)
    {
	LinkedHashSet<Instr> r = new LinkedHashSet<Instr>();
	for (Instr m : moveList[n])
	    if (activeMoves.contains(m) || worklistMoves.contains(m))
		r.add(m);
	return r;
    }

    private boolean moveRelated(int n)
    {
	for (Instr m : moveList[n])
	    if (activeMoves.contains(m) || worklistMoves.contains(m))
		return true;
	return false;
    }

    private List<Integer> adjacent(int n)
    {
	ArrayList<Integer> r = new ArrayList<Integer>();
	for (int m : adjList[n])
	    if (!onStack[m] && !coalesced[m])
		r.add(m);
	return r;
    }

    private int getAlias(int n)
    {
	while (coalesced[n]) n = alias[n];
	return n;
    }

    private void makeWorklist(List<Integer> initial)
    {
	for (int n : initial)
	{
	    if (degree[n] >= K) spillWL.add(n);
	    else if (moveRelated(n)) freezeWL.add(n);
	    else simplifyWL.add(n);
	}
    }

    private void enableMoves(List<Integer> nodes)
    {
	for (int n : nodes)
	    for (Instr m : nodeMoves(n))
		if (activeMoves.contains(m))
		{
		    activeMoves.remove(m);
		    worklistMoves.add(m);
		}
    }

    private void decrementDegree(int m)
    {
	int d = degree[m];
	degree[m] = d - 1;
	if (d == K)
	{
	    ArrayList<Integer> l = new ArrayList<Integer>(adjacent(m));
	    l.add(m);
	    enableMoves(l);
	    spillWL.remove(m);
	    if (moveRelated(m)) freezeWL.add(m);
	    else simplifyWL.add(m);
	}
    }

    private void simplify()
    {
	int n = simplifyWL.pick();
	if (DEBUG) System.err.println("simplify t" + n + " deg=" + degree[n]);
	simplifyWL.remove(n);
	selectStack.addFirst(n);
	onStack[n] = true;
	for (int m : adjacent(n))
	    decrementDegree(m);
    }

    private void addWorkList(int u)
    {
	if (!pre(u) && !moveRelated(u) && degree[u] < K)
	{
	    freezeWL.remove(u);
	    simplifyWL.add(u);
	}
    }

    private boolean ok(int t, int r)
    {
	return degree[t] < K || pre(t) || adjSet.contains(key(t, r));
    }

    private boolean conservative(List<Integer> nodes)
    {
	int k = 0;
	for (int n : nodes)
	    if (degree[n] >= K) k++;
	return k < K;
    }

    private void combine(int u, int v)
    {
	if (!freezeWL.remove(v)) spillWL.remove(v);
	coalesced[v] = true;
	alias[v] = u;
	moveList[u].addAll(moveList[v]);
	ArrayList<Integer> one = new ArrayList<Integer>();
	one.add(v);
	enableMoves(one);
	for (int t : adjacent(v))
	{
	    addEdge(t, u);
	    decrementDegree(t);
	}
	if (degree[u] >= K && freezeWL.contains(u))
	{
	    freezeWL.remove(u);
	    spillWL.add(u);
	}
    }

    private void coalesce()
    {
	Instr m;
	if (MOVES.equals("last"))
	{
	    m = null;
	    for (Instr x : worklistMoves) m = x;
	}
	else
	    m = worklistMoves.iterator().next();
	int x = getAlias(((MOVE) m).dst().number());
	int y = getAlias(((MOVE) m).src().number());
	int u, v;
	if (pre(y)) { u = y; v = x; } else { u = x; v = y; }
	worklistMoves.remove(m);
	if (DEBUG) System.err.println("coalesce? t" + u + " <- t" + v + " degv=" + degree[v]);
	if (u == v)
	{
	    addWorkList(u);
	}
	else if (pre(v) || adjSet.contains(key(u, v)))
	{
	    addWorkList(u);
	    addWorkList(v);
	}
	else
	{
	    boolean george = false;
	    if (pre(u))
	    {
		george = true;
		for (int t : adjacent(v))
		    if (!ok(t, u)) { george = false; break; }
	    }
	    boolean briggs = false;
	    if (!pre(u))
	    {
		ArrayList<Integer> both = new ArrayList<Integer>(adjacent(u));
		for (int t : adjacent(v))
		    if (!both.contains(t)) both.add(t);
		briggs = conservative(both);
	    }
	    if (DEBUG) System.err.println("   george=" + george + " briggs=" + briggs);
	    if (george || briggs)
	    {
		combine(u, v);
		addWorkList(u);
	    }
	    else
		activeMoves.add(m);
	}
    }

    private void freezeMoves(int u)
    {
	for (Instr m : nodeMoves(u))
	{
	    int x = ((MOVE) m).dst().number();
	    int y = ((MOVE) m).src().number();
	    int v;
	    if (getAlias(y) == getAlias(u)) v = getAlias(x);
	    else v = getAlias(y);
	    activeMoves.remove(m);
	    if (nodeMoves(v).isEmpty() && degree[v] < K)
	    {
		freezeWL.remove(v);
		simplifyWL.add(v);
	    }
	}
    }

    private void freeze()
    {
	int u = freezeWL.pick();
	freezeWL.remove(u);
	simplifyWL.add(u);
	freezeMoves(u);
    }

    private void selectSpill()
    {
	int m = -1;
	if (DEBUG) System.err.println("selectSpill from " + spillWL.raw());
	if (SPILL.equals("first"))
	    m = spillWL.pick();
	else
	{
	    double best = Double.MAX_VALUE;
	    for (int n : spillWL.raw())
	    {
		double cost;
		if (SPILL.equals("maxdeg")) cost = -degree[n];
		else if (SPILL.equals("mindeg")) cost = degree[n];
		else if (SPILL.equals("count")) cost = useDefCount[n];
		else if (SPILL.equals("countdeg")) cost = useDefCount[n] * 1000.0 + degree[n];
		else if (SPILL.equals("highnum")) cost = -n;
		else if (SPILL.equals("degcost")) cost = (double) degree[n] / useDefCount[n];
		else cost = (double) useDefCount[n] / degree[n];
		if (m < 0 || cost < best) { best = cost; m = n; }
	    }
	}
	if (DEBUG) System.err.println("  spill candidate t" + m + " deg=" + degree[m]);
	spillWL.remove(m);
	simplifyWL.add(m);
	freezeMoves(m);
    }

    private void assignColors()
    {
	while (!selectStack.isEmpty())
	{
	    int n = selectStack.removeFirst();
	    ArrayList<Temp> ok = new ArrayList<Temp>();
	    for (Temp c : colors) ok.add(c);
	    for (int w : adjList[n])
	    {
		int a = getAlias(w);
		if (coloredFlag[a] || pre(a))
		    ok.remove(col[a]);
	    }
	    if (DEBUG) System.err.println("color t" + n + " ok=" + ok.size());
	    if (ok.isEmpty())
	    {
		spilledFlag[n] = true;
		spilledNodes.add(n);
	    }
	    else
	    {
		coloredFlag[n] = true;
		col[n] = COLOR.equals("last") ? ok.get(ok.size() - 1) : ok.get(0);
	    }
	}
	for (int n = 0; n < N; n++)
	    if (coalesced[n])
		col[n] = col[getAlias(n)];
    }

    /* ------------------------------------------------------------------ */
    /* Spilling                                                            */
    /* ------------------------------------------------------------------ */

    private String frameSize()
    {
	return frame.name + "_framesize";
    }

    private void rewriteProgram()
    {
	for (int v : spilledNodes)
	{
	    Temp spilled = Temp.forNumber(v);
	    int off = frame.allocSpill();
	    ArrayList<Instr> out = new ArrayList<Instr>();
	    for (Instr in : code)
	    {
		boolean uses = false, defs = false;
		if (in.use != null) for (Temp t : in.use) if (t == spilled) uses = true;
		if (in.def != null) for (Temp t : in.def) if (t == spilled) defs = true;
		if (!uses && !defs) { out.add(in); continue; }
		Temp fresh = new Temp();
		if (uses)
		{
		    in.replaceUse(spilled, fresh);
		    out.add(new OPER("\tlw\t`d0,\t" + off + "+" + frameSize()
				     + "(`s0)",
				     new Temp[] { fresh },
				     new Temp[] { RiscvFrame.SP }, null));
		}
		if (defs) in.replaceDef(spilled, fresh);
		out.add(in);
		if (defs)
		{
		    out.add(new OPER("\tsw\t`s0,\t" + off + "+" + frameSize()
				     + "(`s1)",
				     null,
				     new Temp[] { fresh, RiscvFrame.SP }, null));
		}
	    }
	    code = out;
	}
    }

    /* ------------------------------------------------------------------ */
    /* Driver                                                              */
    /* ------------------------------------------------------------------ */

    public void allocate()
    {
	for (int round = 0; ; round++)
	{
	    if (round > 50) throw new Error("register allocation does not converge");
	    build();
	    simplifyWL = new NodeSet(System.getProperty("ra.swl", WL));
	    freezeWL = new NodeSet(System.getProperty("ra.fwl", "fifo"));
	    spillWL = new NodeSet(System.getProperty("ra.pwl", WL));
	    selectStack = new LinkedList<Integer>();
	    spilledNodes = new ArrayList<Integer>();

	    ArrayList<Integer> initial = new ArrayList<Integer>();
	    if (INIT.equals("num"))
	    {
		for (int n = regLimit; n < N; n++)
		    if (seen[n]) initial.add(n);
	    }
	    else
	    {
		// order of first appearance in the program
		HashSet<Integer> got = new HashSet<Integer>();
		for (Instr in : code)
		{
		    if (in.def != null) for (Temp t : in.def)
			if (t.number() >= regLimit && got.add(t.number()))
			    initial.add(t.number());
		    if (in.use != null) for (Temp t : in.use)
			if (t.number() >= regLimit && got.add(t.number()))
			    initial.add(t.number());
		}
	    }
	    makeWorklist(initial);

	    do
	    {
		if (!simplifyWL.isEmpty()) simplify();
		else if (!worklistMoves.isEmpty()) coalesce();
		else if (!freezeWL.isEmpty()) freeze();
		else if (!spillWL.isEmpty()) selectSpill();
	    }
	    while (!simplifyWL.isEmpty() || !worklistMoves.isEmpty()
		   || !freezeWL.isEmpty() || !spillWL.isEmpty());

	    assignColors();
	    if (spilledNodes.isEmpty()) break;
	    rewriteProgram();
	}

	for (int n = 0; n < N; n++)
	    if (col[n] != null) color.put(Temp.forNumber(n), col[n]);

	// Delete the moves that became "mv r, r".
	ArrayList<Instr> kept = new ArrayList<Instr>();
	for (Instr in : code)
	{
	    if (in instanceof MOVE)
	    {
		Temp d = color.get(((MOVE) in).dst());
		Temp s = color.get(((MOVE) in).src());
		if (d != null && d == s) continue;
	    }
	    kept.add(in);
	}
	code = kept;
    }
}
