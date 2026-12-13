package com.mashvpn.riotech.activity;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.mashvpn.riotech.R;
import com.mashvpn.riotech.utils.Utils;

public class TutorialActivity extends AppCompatActivity {
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tutorial);
        Utils.setTools("Tutorial & Guide", this);
    }
}
