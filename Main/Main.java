/**
 * COSC 4400 - Project 9
 * The complete compiler: reads a Concurrent MiniJava program (a .java file
 * or standard input), parses, type checks, translates, canonicalizes,
 * selects instructions, allocates registers, and writes RISC-V assembly to
 * the file program.S.
 * @authors Michael Pogorelec
 * Instructor Dr. Brylow
 * TA-BOT:MAILTO michael.pogorelec@marquette.edu
 */
package Main;

import java.io.PrintWriter;
import java.util.LinkedList;
import java.util.List;

public class Main
{
    static final String VERSION = "COSC 4400 Compiler Fall 2026";

    public static void usage()
    {
	System.err.println("Usage:  java Main.Main [-o file.S] [file.java | -]");
	System.err.println("\t(with no file, the program is read from standard input;");
	System.err.println("\t the assembly is written to program.S unless -o is given)");
	System.exit(-2);
    }

    /** A vtable that holds nothing but the main method is not emitted. */
    private static boolean mainOnlyVtable(String data)
    {
	return data.matches("(?s)\\s*\\.data\\s+\\w+__vtable:\\s+\\.word\\s+\\w+__main\\s*");
    }

    public static void main(String[] args)
    {
	String out = "program.S";
	java.io.Reader reader = null;
	for (int i = 0; i < args.length; i++)
	{
	    if (args[i].equals("-v"))
	    {
		System.out.println(VERSION);
		return;
	    }
	    else if (args[i].equals("-o") && i + 1 < args.length)
		out = args[++i];
	    else if (args[i].equals("-"))
		reader = new java.io.InputStreamReader(System.in);
	    else if (args[i].startsWith("-"))
		usage();
	    else
	    {
		try { reader = new java.io.FileReader(args[i]); }
		catch (java.io.FileNotFoundException e)
		{
		    System.err.println("File Not Found: " + args[i]);
		    System.exit(-1);
		}
	    }
	}
	if (reader == null)
	    reader = new java.io.InputStreamReader(System.in);

	Riscv.Codegen.finalOutput = true;
	List<Translate.Frag> frags = null;
	try { frags = Assem.Main.readFrags(reader, false); }
	catch (Parse.ParseException p)
	{
	    System.err.println(p.toString());
	    System.exit(-1);
	}
	if (frags == null) System.exit(1);   // type errors were reported

	PrintWriter writer = null;
	try { writer = new PrintWriter(new java.io.FileWriter(out)); }
	catch (java.io.IOException e)
	{
	    System.err.println("Cannot write " + out + ": " + e.getMessage());
	    System.exit(-1);
	}

	writer.println("#include <riscv.h>");
	for (Translate.Frag frag : frags)
	{
	    if (frag instanceof Translate.DataFrag)
	    {
		String data = ((Translate.DataFrag) frag).data;
		if (!mainOnlyVtable(data))
		    writer.println(data);
		continue;
	    }
	    Translate.ProcFrag p = (Translate.ProcFrag) frag;
	    Riscv.RiscvFrame frame = (Riscv.RiscvFrame) p.frame;

	    List<Tree.Stm> traced = new LinkedList<Tree.Stm>();
	    if (p.body != null)
	    {
		LinkedList<Tree.Stm> stms = Canon.Canon.linearize(p.body);
		Canon.BasicBlocks blocks = new Canon.BasicBlocks(stms);
		new Canon.TraceSchedule(blocks, traced);
	    }
	    frame.procEntryExit1(traced);
	    List<Assem.Instr> code =
		new java.util.ArrayList<Assem.Instr>(frame.codeGen(traced));
	    frame.procEntryExit2(code);

	    RegAlloc.RegAlloc alloc = new RegAlloc.RegAlloc(frame, code);
	    alloc.allocate();
	    frame.procEntryExit3(writer, alloc.instrs(), alloc.color);
	}
	writer.close();
    }
}
