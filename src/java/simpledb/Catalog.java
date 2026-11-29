package simpledb;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class Catalog {

    private static class Table {
        final DbFile file;
        final String name;
        final String pkey;

        Table(DbFile file, String name, String pkey) {
            this.file = file;
            this.name = name;
            this.pkey = pkey;
        }
    }

    private final ConcurrentHashMap<String, Table> nameToTable;
    private final ConcurrentHashMap<Integer, Table> idToTable;

    public Catalog() {
        nameToTable = new ConcurrentHashMap<String, Table>();
        idToTable = new ConcurrentHashMap<Integer, Table>();
    }

    public void addTable(DbFile file, String name, String pkeyField) {
        Table table = new Table(file, name, pkeyField);
        idToTable.put(file.getId(), table);
        nameToTable.put(name, table);
    }

    public void addTable(DbFile file, String name) {
        addTable(file, name, "");
    }

    public void addTable(DbFile file) {
        addTable(file, (UUID.randomUUID()).toString());
    }

    public int getTableId(String name) throws NoSuchElementException {
        if (name == null) {
            throw new NoSuchElementException("no table named null");
        }
        Table table = nameToTable.get(name);
        if (table == null) {
            throw new NoSuchElementException("no table named " + name);
        }
        return table.file.getId();
    }

    public TupleDesc getTupleDesc(int tableid) throws NoSuchElementException {
        Table table = idToTable.get(tableid);
        if (table == null) {
            throw new NoSuchElementException("no table with id " + tableid);
        }
        return table.file.getTupleDesc();
    }

    public DbFile getDatabaseFile(int tableid) throws NoSuchElementException {
        Table table = idToTable.get(tableid);
        if (table == null) {
            throw new NoSuchElementException("no table with id " + tableid);
        }
        return table.file;
    }

    public String getPrimaryKey(int tableid) {
        Table table = idToTable.get(tableid);
        if (table == null) {
            throw new NoSuchElementException("no table with id " + tableid);
        }
        return table.pkey;
    }

    public Iterator<Integer> tableIdIterator() {
        return idToTable.keySet().iterator();
    }

    public String getTableName(int id) {
        Table table = idToTable.get(id);
        if (table == null) {
            throw new NoSuchElementException("no table with id " + id);
        }
        return table.name;
    }

    public void clear() {
        idToTable.clear();
        nameToTable.clear();
    }

    public void loadSchema(String catalogFile) {
        String line = "";
        String baseFolder = new File(new File(catalogFile).getAbsolutePath()).getParent();
        try {
            BufferedReader br = new BufferedReader(new FileReader(new File(catalogFile)));
            while ((line = br.readLine()) != null) {
                String name = line.substring(0, line.indexOf("(")).trim();
                String fields = line.substring(line.indexOf("(") + 1, line.indexOf(")")).trim();
                String[] els = fields.split(",");
                ArrayList<String> names = new ArrayList<String>();
                ArrayList<Type> types = new ArrayList<Type>();
                String primaryKey = "";
                for (String e : els) {
                    String[] els2 = e.trim().split(" ");
                    names.add(els2[0].trim());
                    if (els2[1].trim().toLowerCase().equals("int")) {
                        types.add(Type.INT_TYPE);
                    } else if (els2[1].trim().toLowerCase().equals("string")) {
                        types.add(Type.STRING_TYPE);
                    } else {
                        System.out.println("Unknown type " + els2[1]);
                        System.exit(0);
                    }
                    if (els2.length == 3) {
                        if (els2[2].trim().equals("pk")) {
                            primaryKey = els2[0].trim();
                        } else {
                            System.out.println("Unknown annotation " + els2[2]);
                            System.exit(0);
                        }
                    }
                }
                Type[] typeAr = types.toArray(new Type[0]);
                String[] namesAr = names.toArray(new String[0]);
                TupleDesc t = new TupleDesc(typeAr, namesAr);
                HeapFile tabHf = new HeapFile(new File(baseFolder + "/" + name + ".dat"), t);
                addTable(tabHf, name, primaryKey);
                System.out.println("Added table : " + name + " with schema " + t);
            }
        } catch (IOException e) {
            e.printStackTrace();
            System.exit(0);
        } catch (IndexOutOfBoundsException e) {
            System.out.println("Invalid catalog entry : " + line);
            System.exit(0);
        }
    }
}
