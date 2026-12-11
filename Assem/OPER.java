/* Copyright (C) 1997-2003, Purdue Research Foundation of Purdue University.
 * All rights reserved.  */
package Assem;
import Temp.Temp;
import Temp.Label;
import java.util.List;

/**
 * Holds an assembly-instruction, a list of operand registers,
 *  and a list of result registers.
 */

public class OPER extends Instr 
{
    public OPER(String a, Temp[] d, Temp[] s)                 { this(a, d, s, null, null); }
    public OPER(String a, Temp[] d, Temp[] s, List<Label> j)  { this(a, d, s, j, null); }
    public OPER(String a, Temp[] d, Temp[] s, List<Label> j, List<Label> n) 
    {
	assem = a;
	use = s;
	def = d;
	jumps = j;
	names = n;
    }

    public void output(java.io.PrintWriter writer)
    {
	writer.print("  OPER(\"" + assem + "\"");
	super.output(writer);
	writer.println(")");
    }
}

