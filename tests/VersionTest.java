package com.waxy.manager;
public class VersionTest {
    static void expect(int expected,String a,String b){
        Integer x=ReleaseVersion.compare(a,b);
        if(x==null||Integer.signum(x)!=expected)throw new AssertionError(a+" vs "+b+" = "+x);
    }
    public static void main(String[] args){
        expect(1,"v0.5.17","0.5.16");
        expect(1,"0.1.4-alpha","0.1.3-alpha");
        expect(0,"v1.2.0","1.2");
        expect(-1,"1.0-alpha","1.0");
        expect(1,"1.0-rc2","1.0-rc1");
        expect(1,"1.0-beta","1.0-alpha");
        if(ReleaseVersion.compare("release-build","1.0")!=null)throw new AssertionError("Invalid tag");
        System.out.println("Version comparison: 7 tests passed");
    }
}
