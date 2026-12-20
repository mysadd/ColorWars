package war;

import javafx.scene.canvas.*;
import javafx.scene.paint.Color;
import javafx.scene.text.*;
import java.util.*;

final class Ink {
    static final Color black=Color.web("#191917"),paper=Color.web("#fff8e6"),gray=Color.web("#bdb9ae"),
        rule=Color.web("#494943"),gold=Color.web("#ffcf38");
    static final Map<Integer,Font> fonts=new HashMap<>();
    static void type(GraphicsContext g,String text,double x,double y,int size,Color c,double width){
        g.setFont(fonts.computeIfAbsent(size,k->Font.font(k>=26?"Impact":"Trebuchet MS",FontWeight.BOLD,k)));
        g.setFill(c);g.fillText(text,x,y,width);
    }
    static void dot(GraphicsContext g,Color c,double x,double y,double r){
        g.setFill(c);g.fillOval(x-r,y-r,2*r,2*r);
    }
    // Four distinct silhouettes share the same pair of eyes.
    static void face(GraphicsContext g,int id,double x,double y,double size,double dx,double dy,double pulse){
        g.save();g.translate(x,y);g.scale(size/40,size/40);
        g.setFill(MatchView.ink[id]);g.setStroke(black);g.setLineWidth(3.2);g.setLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
        if(id==1){
            g.beginPath();g.moveTo(-18,7);g.lineTo(-18,-17);g.lineTo(-7,-12);
            g.lineTo(7,-12);g.lineTo(18,-17);g.lineTo(18,7);g.quadraticCurveTo(18,17,8,17);
            g.lineTo(-8,17);g.quadraticCurveTo(-18,17,-18,7);g.closePath();g.fill();g.stroke();
        }else if(id==2){
            g.fillOval(-18,-18,36,36);g.strokeOval(-18,-18,36,36);
        }else if(id==3){
            g.beginPath();g.moveTo(-18,16);g.lineTo(-18,0);g.bezierCurveTo(-18,-25,18,-25,18,0);
            g.lineTo(18,16);g.lineTo(9,11);g.lineTo(0,17);g.lineTo(-9,11);g.closePath();g.fill();g.stroke();
        }else{
            g.rotate(-12);g.fillRoundRect(-17,-17,34,34,10,10);g.strokeRoundRect(-17,-17,34,34,10,10);g.rotate(12);
        }
        for(int sign:new int[]{-1,1}){
            double ex=sign*7;
            g.setFill(Color.WHITE);g.fillOval(ex-6.8,-9-pulse*2,13.6,18+pulse*3);
            dot(g,black,ex+dx*2.8+sign*(-.9),dy*3,3.6+pulse*.8);
        }
        g.restore();
    }
    static void mark(GraphicsContext g,double x,double y,double scale){
        g.save();g.translate(x,y);g.scale(scale,scale);g.rotate(-4);
        type(g,"C",0,45,52,paper,29);face(g,1,49,26,41,1,0,0);
        type(g,"LOR",70,45,52,paper,84);
        type(g,"WARS",36,92,56,gold,146);
        g.restore();
    }
    static Canvas wordmark(){
        Canvas c=new Canvas(128,65);mark(c.getGraphicsContext2D(),2,7,.64);return c;
    }
    static void icon(GraphicsContext g,String action,double x,double y,double size,Color c){
        g.save();g.translate(x,y);g.scale(size/48,size/48);g.setFill(c);g.setStroke(c);
        g.setLineWidth(4);g.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        switch(action){
            case "BOOST"->{
                for(int i=-1;i<=1;i++)g.fillPolygon(new double[]{-11+i*14,-3+i*14,7+i*14,-3+i*14,-11+i*14,-1+i*14},
                    new double[]{-15,-15,0,15,15,0},6);
            }
            case "BOMB"->{
                dot(g,c,-4,5,16);g.fillRect(-10,-15,13,7);
                g.strokeLine(-3,-15,4,-21);g.strokeLine(4,-21,10,-17);
                for(int i=0;i<4;i++){g.save();g.translate(15,-13);g.rotate(i*90+20);g.strokeLine(0,4,0,7);g.restore();}
                dot(g,black,-9,1,3.5);
            }
            default->{
                g.rotate(32);g.fillRoundRect(-17,-19,30,13,4,4);
                g.strokeLine(17,-13,17,-2);g.strokeLine(17,-2,0,3);
                g.fillRoundRect(-4,2,8,20,5,5);g.fillRect(-15,-5,4,8);
            }
        }
        g.restore();
    }
}
